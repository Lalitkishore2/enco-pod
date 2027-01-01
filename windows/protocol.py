"""Enco Buds3 Pro+ protocol subset. See ../protocol for the evidence ledger.

Decode unknown devices read-only. A write needs the exact profile, its
capability bit and the value reported on this connection.
"""

import struct
from dataclasses import dataclass, field

MODEL_ID = 0x06A010
NOISE = {1: "ANC", 2: "Off", 4: "Transparency"}
PRESETS = {0: "Original Sound", 1: "Bass Boost", 2: "Clear Vocals"}
ACTIONS = {1: "Single tap", 2: "Double tap", 3: "Triple tap", 6: "Long hold"}
FUNCTIONS = {
    0: "None",
    1: "Play / pause",
    3: "Assistant",
    5: "Previous track",
    6: "Next track",
    17: "Game mode",
    11: "Volume up",
    12: "Volume down",
}
AVAILABLE = {1: (0, 1), 2: (0, 1, 3, 5, 6, 17), 3: (0, 3, 5, 6, 17), 6: (0, 11, 12)}
FEATURES = b"\x05\x05\x0b\x11\x06\x1b"
READ = {
    "custom": (0x122, b""),
    "noise": (0x10C, b"\x01\x01"),
    "hold": (0x10C, b"\x02\x01"),
    "eq": (0x10F, b""),
    "touch": (0x108, b""),
    "game": (0x10D, FEATURES),
    "dual": (0x10D, FEATURES),
    "battery": (0x106, b""),
    "devices": (0x112, b""),
}
ALLOWED = {
    0x100,
    0x103,
    0x105,
    0x106,
    0x108,
    0x10C,
    0x10D,
    0x10F,
    0x112,
    0x122,
    0x418,
    0x200,
    0x201,
    0x205,
    0x400,
    0x401,
    0x403,
    0x404,
    0x406,
}
BITS = {
    "custom": 34,
    "touch": 3,
    "ring": 5,
    "game": 7,
    "dual": 7,
    "noise": 8,
    "hold": 8,
    "eq": 10,
    "devices": 29,
}


def encode(command: int, seq: int, payload: bytes = b"") -> bytes:
    if command not in ALLOWED or len(payload) > 640:
        raise ValueError("Command outside Enco Pod profile")
    size = 7 + len(payload)
    length = bytes([size]) if size < 128 else bytes([0x80 | (size & 127), size >> 7])
    return (
        b"\xaa" + length + struct.pack("<HHBH", 0, command, seq, len(payload)) + payload
    )


class Decoder:
    def __init__(self):
        self.buffer = bytearray()
        self.fragments = bytearray()
        self.next_part = 0

    def feed(self, chunk: bytes):
        self.buffer.extend(chunk)
        b = self.buffer
        while b:
            head = b.find(0xAA)
            if head < 0:
                b.clear()
                return
            del b[:head]
            if len(b) < 2 or b[1] >= 128 and len(b) < 3:
                return
            pos = 2 if b[1] < 128 else 3
            size = b[1] if pos == 2 else (b[1] & 127) | (b[2] << 7)
            if size < 4 or size > 4096:
                del b[:1]
                continue
            if len(b) < pos + size:
                return
            frame = bytes(b[pos : pos + size])
            del b[: pos + size]
            kind = frame[0] & ~8
            if kind == 0:
                data = frame[2:]
            elif kind in (1, 2, 3):
                if kind == 1:
                    self.fragments.clear()
                    self.next_part = 0
                if (
                    frame[2] != self.next_part
                    or (kind != 1 and not self.fragments)
                    or len(self.fragments) + size > 8192
                ):
                    self.fragments.clear()
                    continue
                self.fragments.extend(frame[3:])
                self.next_part += 1
                if kind != 3:
                    continue
                data = bytes(self.fragments)
                self.fragments.clear()
            else:
                continue
            if len(data) >= 5:
                code, seq, length = struct.unpack_from("<HBH", data)
                if length <= len(data) - 5:
                    yield code, seq, data[5 : 5 + length]


def items(data: bytes, width: int, maximum: int):
    if data and 0 < data[0] <= maximum and len(data) == 1 + width * data[0]:
        return tuple(data[i : i + width] for i in range(1, len(data), width))
    return ()


def names(data: bytes):
    if not data or data[0] > 32:
        return None
    result = []
    ix = 1
    for _ in range(data[0]):
        if ix + 10 > len(data):
            return None
        size, state, flags, n = data[ix + 6 : ix + 10]
        if size != n + 3 or ix + 7 + size > len(data):
            return None
        title = data[ix + 10 : ix + 10 + n].decode("utf8", errors="replace")
        if state == 2:
            title = (
                "".join(x for x in title if x.isprintable())[:36] or "Connected device"
            )
            result.append(title + (" (playing)" if flags & 4 else ""))
        ix += 7 + size
    return tuple(result) if ix == len(data) else None


@dataclass(frozen=True)
class Custom:
    id: int = 0
    name: str = "My EQ"
    bands: tuple = (62, 250, 1000, 4000, 8000, 16000)
    levels: tuple = (0, 0, 0, 0, 0, 0)
    low: int = -6
    high: int = 6
    selected: bool = field(default=False, compare=False)

    def serialize(self, current):
        if self.id == 0:
            if len(current) >= 3:
                raise ValueError("The earbud preset list is full.")
            template = Custom()
        else:
            template = next((c for c in current if c.id == self.id), None)
        title = self.name.encode("utf8")
        if (
            not template
            or not self.name.strip()
            or not self.name.isprintable()
            or len(title) > 20
        ):
            raise ValueError("Use a short printable preset name.")
        if (
            self.bands != template.bands
            or self.low != template.low
            or self.high != template.high
            or any(
                (not self.id or self.name != template.name)
                and c.id != self.id
                and c.name.casefold() == self.name.casefold()
                for c in current
            )
            or len(self.levels) != len(self.bands)
            or any(not template.low <= gain <= template.high for gain in self.levels)
        ):
            raise ValueError("Unexpected band or gain. Refresh and try again.")
        head = struct.pack(
            "<BbbBB",
            2 if self.id else 1,
            template.low,
            template.high,
            self.id,
            len(title),
        )
        data = b"".join(
            struct.pack("<Hb", f, g)
            for f, g in zip(self.bands, self.levels, strict=True)
        )
        return head + title + bytes([len(self.bands)]) + data


def customs(payload):
    if not payload or payload[0] > 3:
        return None
    result = []
    pos = 1
    for _ in range(payload[0]):
        if pos + 6 > len(payload):
            return None
        selected, low, high, idx, size = struct.unpack_from("<BbbBB", payload, pos)
        if selected not in (0, 1) or not -6 <= low < 0 or not 0 < high <= 6:
            return None
        pos += 5
        if (
            not 1 <= size <= 20
            or pos + size >= len(payload)
            or idx not in range(3, 10)
            or any(c.id == idx for c in result)
        ):
            return None
        title = payload[pos : pos + size].decode("utf8", errors="replace")
        if not title.strip() or not title.isprintable() or "�" in title:
            return None
        pos += size
        count = payload[pos]
        pos += 1
        if not 1 <= count <= 10 or pos + 3 * count > len(payload):
            return None
        bands, levels = [], []
        for _ in range(count):
            frequency, gain = struct.unpack_from("<Hb", payload, pos)
            if (
                not (bands[-1] if bands else 0) < frequency <= 24000
                or not low <= gain <= high
            ):
                return None
            bands.append(frequency)
            levels.append(gain)
            pos += 3
        if selected and any(c.selected for c in result):
            return None
        result.append(
            Custom(idx, title, tuple(bands), tuple(levels), low, high, bool(selected))
        )
    return tuple(result) if pos == len(payload) else None


@dataclass
class Report:
    model: int | None = None
    capabilities: int | None = None
    battery: dict = field(default_factory=dict)
    noise: int | None = None
    hold: int | None = None
    eq: int | None = None
    game: int | None = None
    dual: int | None = None
    firmware: str = ""
    devices: tuple = ()
    touch: tuple = ()
    offered: tuple = ()
    custom: tuple | None = None
    confirmed_custom: Custom | None = None

    def bit(self, n):
        return bool((self.capabilities or 0) & 1 << n)

    @property
    def compatible(self):
        # Permit discovery while 0103 is outstanding. Session gates hardware writes.
        return self.model in (None, MODEL_ID)

    @property
    def active_eq(self):
        if self.eq in PRESETS or any(
            p.id == self.eq and p.selected for p in self.custom or ()
        ):
            return self.eq
        return None

    def can(self, name):
        if not self.compatible or name not in BITS or not self.bit(BITS[name]):
            return False
        if name == "ring":
            return bool(self.battery)
        if name == "touch":
            return bool(self.touch)
        return getattr(self, name) is not None

    def apply(self, code: int, payload: bytes):
        # Never treat an empty or declined list response as the previous list.
        if code == 0x8122 and (len(payload) < 2 or payload[0] != 0):
            self.custom = None
            self.confirmed_custom = None
            return
        if not payload:
            return
        push = code == 0x204
        if push:
            event, data = payload[0], payload[1:]
            if event == 5 and data in (b"\0", b"\1") and self.game is not None:
                self.game = data[0]
                return
            code = {1: 0x8106, 3: 0x810C, 6: 0x8112}.get(event)
        elif code == 0x503 and self.compatible:
            for key, value in items(payload, 2, 32):
                if key == 6 and self.game is not None and value in (0, 1):
                    self.game = value
                if key == 17 and self.dual is not None and value in (0, 1):
                    self.dual = value
            return
        elif code == 0x506 and self.custom is not None:
            code, data = 0x8122, payload
        elif code == 0x504 and self.eq is not None:
            code, data = 0x810F, payload
        elif not payload[0]:
            data = payload[1:]
        else:
            return
        if not data:
            return
        if code == 0x8100:
            self.capabilities = int.from_bytes(data[:12], "little")
        elif code == 0x8103 and len(data) >= 3 and self.compatible:
            self.model = int.from_bytes(data[:3], "little")
        elif code == 0x8200 and len(data) == data[0] + 1:
            self.offered = tuple(c for c in (1, 3, 5, 6) if c in data[1:])
        elif code == 0x8106:
            pairs = items(data, 2, 3)
            if (
                pairs
                and len({p[0] for p in pairs}) == len(pairs)
                and all(p[0] in (1, 2, 3) for p in pairs)
            ):
                if not push:
                    self.battery.clear()
                for part, raw in pairs:
                    if 1 <= raw & 127 <= 100:
                        self.battery[part] = (raw & 127, bool(raw & 128))
                    else:
                        self.battery.pop(part, None)
        elif code == 0x8105 and len(data) < 128:
            parts = data[1:].decode("ascii", errors="ignore").split(",")
            if len(parts) == 3 * data[0]:
                self.firmware = ".".join(
                    parts[i + 2]
                    for i in range(0, len(parts), 3)
                    if parts[i + 1] == "2" and parts[i + 2].isdigit()
                )
        elif not self.compatible:
            return
        elif code == 0x810C and 3 <= len(data) <= 6:
            value = int.from_bytes(data[2:], "little")
            if data[:2] == b"\1\1":
                self.noise = value if value in NOISE else None
            elif data[:2] == b"\2\1":
                self.hold = value if 0 < value < 8 else None
        elif code == 0x810F:
            self.eq = data[0] if len(data) == 1 and data[0] <= 9 else None
        elif code == 0x8122 and self.bit(34):
            self.custom = customs(data)
        elif code == 0x810D:
            features = dict(items(data, 2, 32))
            self.game = features.get(6) if features.get(6) in (0, 1) else None
            self.dual = features.get(17) if features.get(17) in (0, 1) else None
        elif code == 0x8108:
            table = items(data, 4, 29)
            self.touch = table if len({row[:3] for row in table}) == len(table) else ()
        elif code == 0x8112:
            peers = names(data)
            if peers is not None:
                self.devices = peers

    def command(self, name: str, value) -> tuple[int, bytes]:
        if not self.can(name):
            raise ValueError("The buds haven't confirmed this control.")
        if name == "custom" and isinstance(value, Custom):
            return 0x418, value.serialize(self.custom)
        if name == "noise" and value in NOISE:
            return 0x404, bytes((1, 1, value))
        if name == "hold" and value in range(1, 8):
            return 0x404, bytes((2, 1, value))
        if name == "eq" and value in PRESETS:
            return 0x406, bytes([value])
        if name in ("game", "dual") and value in (0, 1):
            return 0x403, bytes((6 if name == "game" else 17, value))
        if name == "ring" and value in (0, 1):
            return 0x400, bytes([value])
        if name == "touch":
            old, fn = value
            if (
                old in self.touch
                and old[0] in (1, 2)
                and old[1] == 1
                and old[3] in AVAILABLE.get(old[2], ())
                and fn in AVAILABLE.get(old[2], ())
            ):
                rows = b"".join(
                    row if row != old else row[:3] + bytes([fn]) for row in self.touch
                )
                return 0x401, bytes([len(self.touch)]) + rows
        raise ValueError("That selection is unavailable. Refresh and try again.")
