"""Single-reader RFCOMM session. No command survives a lost connection."""

from __future__ import annotations

import copy
import queue
import threading
import time
from collections import deque
from dataclasses import dataclass, replace

import comtypes

import audio
import winlink
from protocol import MODEL_ID, READ, Custom, Decoder, Report, encode


@dataclass(frozen=True)
class Status:
    device: winlink.Device | None = None
    cache: int | None = None
    error: str = ""
    choice: str = ""

    @property
    def connected(self):
        return bool(self.device and self.device.connected)

    @property
    def enco(self):
        return bool(self.device and self.device.enco)


@dataclass(frozen=True)
class EditPreset:
    original: Custom
    draft: Custom


@dataclass
class Pending:
    name: str
    value: object
    command: int
    sequence: int
    started: float
    read: bool = False
    check_seq: int | None = None
    assigned: int | None = None
    slot: int | None = None
    eq_seq: int | None = None


class Session:
    def __init__(self, address, report, toast):
        self.address, self.publish, self.toast = address, report, toast
        self.report = Report()
        self.seq = 0
        self.decoder = Decoder()
        self.requests = queue.Queue(8)
        self.reads = deque([(0x100, b""), (0x103, b""), READ["battery"]])
        self.pending = None
        self.closing = threading.Event()
        self.ring_until = 0
        self.due = 0
        self.subscribed = False
        self.initialised = False
        self.launched = 0

    def send(self, cmd, data):
        self.seq = self.seq % 191 + 1
        self.channel.sendall(encode(cmd, self.seq, data))
        self.due = time.monotonic() + 0.2
        return self.seq

    def start_reads(self):
        r = self.report
        if self.initialised or not r.compatible or r.capabilities is None:
            return
        self.initialised = True
        if r.bit(0):
            self.reads.append((0x105, b""))
        self.reads.append((0x200, b""))
        self.refresh()

    def refresh(self):
        r = self.report
        if r.capabilities is None and r.compatible and (0x100, b"") not in self.reads:
            self.reads.extend(((0x100, b""), (0x103, b"")))
        for name, bit in (
            ("battery", None),
            ("noise", 8),
            ("game", 7),
            ("eq", 10),
            ("touch", 3),
            ("hold", 8),
            ("devices", 29),
            ("custom", 34),
        ):
            if (bit is None or r.compatible and r.bit(bit)) and READ[
                name
            ] not in self.reads:
                self.reads.append(READ[name])

    def receive(self, chunk):
        for cmd, seq, payload in self.decoder.feed(chunk):
            self.report.apply(cmd, payload)
            if not self.report.compatible:
                self.reads = deque(
                    read for read in self.reads if read == READ["battery"]
                )
            self.start_reads()
            r = self.report
            if (
                cmd == 0x8200
                and r.offered
                and r.model == MODEL_ID
                and not self.subscribed
            ):
                self.subscribed = True
                if r.bit(22):
                    self.reads.appendleft((0x205, bytes([len(r.offered), *r.offered])))
                else:
                    self.reads.extendleft((0x201, bytes([code])) for code in r.offered)
            p = self.pending
            if (
                p
                and p.name == "custom"
                and cmd == 0x8418
                and seq == p.sequence
                and len(payload) >= 2
                and not payload[0]
            ):
                p.assigned = payload[1]
            if (
                p
                and cmd == (p.command | 0x8000)
                and seq == p.sequence
                and payload
                and payload[0]
            ):
                self.toast(
                    "Wear a bud and try again."
                    if payload[0] == 14
                    else "The buds declined that change."
                )
                self.pending = None
            elif p and p.name == "custom":
                # The saved-slot list and current EQ are independent readings.
                if cmd == 0x8122 and p.check_seq == seq and p.eq_seq is None:
                    p.slot = next(
                        (
                            c.id
                            for c in r.custom or ()
                            if c.selected
                            and (not p.value.id or c.id == p.value.id)
                            and replace(p.value, id=c.id) == c
                        ),
                        None,
                    )
                if (
                    cmd == 0x810F
                    and seq == p.eq_seq
                    and p.slot is not None
                    and payload == bytes((0, p.slot))
                    and r.active_eq == p.slot
                    and r.model == MODEL_ID
                    and r.can("custom")
                    and (p.assigned is None or p.assigned == p.slot)
                    and replace(p.value, id=p.slot) in (r.custom or ())
                ):
                    r.confirmed_custom = p.value
                    self.pending = None
                    self.toast("The buds report this EQ as selected.")
            elif p and self.confirmation(p, cmd, payload):
                match = getattr(r, p.name) == p.value
                if p.name == "touch":
                    old, fn = p.value
                    match = old[:3] + bytes([fn]) in r.touch
                if match:
                    self.pending = None
                    self.toast("Change confirmed by the buds.")
            if cmd == 0x8400 and payload and payload[0]:
                self.toast("The buds declined the ring request.")
            self.publish(copy.deepcopy(r), bool(self.ring_until), bool(self.pending))

    @staticmethod
    def confirmation(change, cmd, payload):
        if not payload:
            return False
        if cmd == (READ[change.name][0] | 0x8000) and payload[0] == 0:
            return (
                change.name not in ("noise", "hold")
                or payload[1:3] == READ[change.name][1]
            )
        if cmd == 0x204:
            if change.name in ("noise", "hold"):
                return payload[0] == 3 and payload[1:3] == READ[change.name][1]
            return change.name == "game" and payload[0] == 5
        if cmd == 0x503 and change.name in ("game", "dual"):
            return (6 if change.name == "game" else 17) in payload[1::2]
        return cmd == 0x504 and change.name == "eq"

    def stop_ring(self):
        self.send(0x400, b"\0")
        self.ring_until = 0
        self.publish(copy.deepcopy(self.report), False, bool(self.pending))

    def step(self, now):
        if self.ring_until and now >= self.ring_until:
            self.stop_ring()
        if now < self.due:
            return
        if not self.requests.empty():
            name, value = self.requests.get_nowait()
            if name == "refresh":
                self.refresh()
            elif name == "ring" and not value:
                self.stop_ring()
                return
            elif self.pending or self.ring_until:
                self.toast("Wait for the previous change or stop the chime first.")
            else:
                try:
                    if self.report.model != MODEL_ID:
                        raise ValueError("Waiting for the Enco product ID.")
                    if name == "custom" and isinstance(value, EditPreset):
                        if (
                            value.original not in (self.report.custom or ())
                            or value.original.id != value.draft.id
                        ):
                            raise ValueError(
                                "This slot changed. Refresh and select the earbud preset again."
                            )
                        value = value.draft
                    code, payload = self.report.command(name, value)
                except ValueError as exc:
                    self.toast(str(exc))
                    return
                if name == "ring":
                    self.ring_until = now + 5
                seq = self.send(code, payload)
                if name == "custom":
                    self.report.confirmed_custom = None
                elif name == "dual" and self.report.bit(29):
                    self.reads.append(READ["devices"])
                if name != "ring":
                    self.pending = Pending(name, value, code, seq, now)
                self.publish(
                    copy.deepcopy(self.report),
                    bool(self.ring_until),
                    bool(self.pending),
                )
                return
        p = self.pending
        if p and now - p.started > 4:
            self.toast("Change unconfirmed. Showing the last reading.")
            self.pending = None
            self.publish(copy.deepcopy(self.report), bool(self.ring_until), False)
        elif p and p.slot is not None and p.eq_seq is None:
            p.eq_seq = self.send(*READ["eq"])
            return
        elif (
            p and not p.read and now - p.started >= (1.4 if p.name == "game" else 0.42)
        ):
            p.read = True
            p.check_seq = self.send(*READ[p.name])
            return
        if self.reads:
            self.send(*self.reads.popleft())

    def run(self):
        with winlink.connect_control(self.address) as self.channel:
            self.launched = time.monotonic()
            last_response = self.launched
            refresh_at = self.launched + 35
            if self.closing.wait(0.3):
                return
            try:
                while not self.closing.is_set():
                    now = time.monotonic()
                    if now >= refresh_at:
                        self.refresh()
                        refresh_at = now + 35
                    if now - last_response > 48 or (
                        now - self.launched > 9
                        and self.report.capabilities is None
                        and not self.report.battery
                    ):
                        raise TimeoutError("No control reply")
                    self.step(now)
                    try:
                        chunk = self.channel.recv(4096)
                    except TimeoutError:
                        continue
                    if not chunk:
                        break
                    self.receive(chunk)
                    last_response = now
            finally:
                if self.ring_until:
                    self.stop_ring()


class Monitor:
    def __init__(self):
        self.events = queue.SimpleQueue()
        self.stop = threading.Event()
        self.check = threading.Event()
        self.session = None
        self.driver = None
        self.active = None
        self.selected = ""
        self.visible_address = None
        self.audio_watch = None
        self.last_audio = None

    def poll_audio(self):
        # Windows can remove or re-create an audio endpoint while the Bluetooth
        # record remains connected. Enumerate on the COM worker, only on demand.
        watch = self.audio_watch
        if watch is None:
            self.last_audio = None
            return
        try:
            snapshot = (audio.routes(), audio.defaults())
        except audio.ERRORS:
            snapshot = None
        event = (watch, snapshot)
        if self.audio_watch is watch and self.last_audio != event:
            self.events.put(("audio", event))
            self.last_audio = event

    def choose(self, key):
        if self.selected != key:
            self.selected = key
            session = self.session
            if session:
                session.closing.set()
            self.check.set()

    def start(self):
        self.driver = threading.Thread(target=self.watch, daemon=True)
        self.driver.start()

    def close(self):
        self.stop.set()
        self.check.set()
        session = self.session
        if session:
            session.closing.set()
        if self.driver:
            self.driver.join(1.2)

    def request(self, name, value=None):
        session = self.session
        if (
            session
            and session.address == self.visible_address
            and not session.closing.is_set()
        ):
            try:
                session.requests.put_nowait((name, value))
            except queue.Full:
                self.events.put(("message", "The buds are busy. Try again shortly."))
        elif name == "refresh":
            self.check.set()
        else:
            self.events.put(("message", "Wait for the buds to reconnect."))

    def watch(self):
        comtypes.CoInitializeEx(comtypes.COINIT_MULTITHREADED)
        try:
            self.poll()
        finally:
            self.end_session()
            comtypes.CoUninitialize()

    def poll(self):
        previous = None
        failures = 0
        retry = 0
        address = None
        self.last_cache = None
        cache_at = 0
        cached_address = None
        while not self.stop.is_set():
            forced = self.check.is_set()
            self.check.clear()
            choice = self.selected
            try:
                device = (
                    audio.selected_output(choice[4:])
                    if choice.startswith("out:")
                    else winlink.selected_pair(choice)
                )
                if (
                    device
                    and device.address
                    and (
                        time.monotonic() >= cache_at
                        or cached_address != device.address
                        or not previous
                        or previous.connected != device.connected
                    )
                ):
                    cached_address = device.address
                    self.last_cache = winlink.cached_level(device.address)
                    cache_at = time.monotonic() + 60
                status = Status(
                    device,
                    self.last_cache if device and device.address else None,
                    choice=choice,
                )
            except OSError as exc:
                status = Status(error=str(exc), choice=choice)
                device = None
            if choice != self.selected:
                continue
            current = device.address if status.connected and status.enco else None
            if current != address or (self.session and self.session.closing.is_set()):
                retry, failures = 0, 0
                self.end_session()
                address = current
            if status != previous:
                self.events.put(("status", status))
                previous = status
            if self.active and not self.active.is_alive():
                self.end_session()
                failures += 1
                retry = time.monotonic() + min(60, 2 ** min(failures, 6))
                self.events.put(
                    ("link", "Controls unavailable. Close other earbud apps. Retrying…")
                )
            if address and not self.session and (time.monotonic() >= retry or forced):
                self.events.put(("link", "Reading the earbuds…"))

                self.session = self.make_session(address)
                self.active = threading.Thread(
                    target=self.connect, args=(self.session,), daemon=True
                )
                self.active.start()
            self.poll_audio()
            self.check.wait(2)

    def make_session(self, address):
        def publish(report, ringing, busy):
            self.events.put(("report", (session, report, ringing, busy)))

        session = Session(
            address, publish, lambda msg: self.events.put(("message", msg))
        )
        return session

    def connect(self, session):
        try:
            session.run()
        except OSError:
            pass

    def end_session(self):
        if self.session:
            self.session.closing.set()
            self.active.join(0.6)
            self.session = self.active = None
