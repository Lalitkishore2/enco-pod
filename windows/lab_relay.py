"""Temporary test rig for the dedicated Android lab variant. No audio or OTA."""

import argparse
import select
import socket
import time
from pathlib import Path

import winlink
from protocol import MODEL_ID, READ, Decoder, Report, encode

READS = set(READ.values()) | {
    (0x100, b""),
    (0x103, b""),
    (0x105, b""),
    (0x200, b""),
    (0x201, bytes([1])),
    (0x205, bytes([1, 1])),
}
FIELDS = {0x404: "noise", 0x406: "eq", 0x403: "game"}


def change(field, value):
    if field == "game" and value in (0, 1):
        return 0x403, bytes([6, value])
    if field == "eq" and value in (0, 1, 2):
        return 0x406, bytes([value])
    if field == "noise" and value in (1, 2, 4):
        return 0x404, bytes([1, 1, value])
    raise ValueError("Unsupported setting")


def log_report(report):
    print(
        "model",
        report.model,
        "levels",
        report.battery,
        "noise",
        report.noise,
        "eq",
        report.eq,
        "game",
        report.game,
        "dual",
        report.dual,
        "touch rows",
        len(report.touch),
        "peers",
        len(report.devices),
        "version",
        report.firmware,
        flush=True,
    )


def relay(client, buds, allow, stop_file):
    requests, replies = Decoder(), Decoder()
    r = Report()
    # Limits apply even if the Android test process goes away.
    pending = {}
    deadline = time.monotonic() + 900
    time.sleep(0.35)
    try:
        while time.monotonic() < deadline and not stop_file.exists():
            if any(time.monotonic() > due for _, due in pending.values()):
                print("Safety return timer reached", flush=True)
                return
            ready, _, _ = select.select([client, buds], [], [], 0.25)
            for conn in ready:
                data = conn.recv(4096)
                if not data:
                    return
                if conn is buds:
                    for cmd, seq, payload in replies.feed(data):
                        r.apply(cmd, payload)
                        if cmd in (
                            0x8106,
                            0x810C,
                            0x810F,
                            0x810D,
                            0x8112,
                            0x8122,
                            0x8105,
                        ):
                            print("READ", hex(cmd), seq, end=" ")
                            log_report(r)
                        if cmd in (0x8404, 0x8406, 0x8403):
                            print("ACK", hex(cmd), seq, payload[:1].hex(), flush=True)
                        for key, (original, _) in list(pending.items()):
                            if (
                                cmd == READ[key][0] | 0x8000
                                and payload[:1] == b"\0"
                                and (key != "noise" or payload[1:3] == bytes([1, 1]))
                                and getattr(r, key) == original
                            ):
                                print("CONFIRMED RESTORED", key, original, flush=True)
                                del pending[key]
                    client.sendall(data)
                    continue
                for cmd, seq, payload in requests.feed(data):
                    if (cmd, payload) not in READS:
                        key = FIELDS.get(cmd)
                        valid = (
                            allow
                            and key
                            and payload
                            and r.model == MODEL_ID
                            and r.can(key)
                            and (not pending or key in pending)
                        )
                        if not valid or change(key, payload[-1]) != (cmd, payload):
                            print("DENIED", hex(cmd), flush=True)
                            continue
                        if key in pending and payload[-1] != pending[key][0]:
                            print("Restore the current setting first", flush=True)
                            continue
                        if key not in pending:
                            original = getattr(r, key)
                            change(key, original)
                            pending[key] = (original, time.monotonic() + 35)
                        print(
                            "WRITE",
                            key,
                            payload[-1],
                            "original",
                            pending[key][0],
                            flush=True,
                        )
                    buds.sendall(encode(cmd, seq, payload))
    finally:
        for key, (original, _) in pending.items():
            restore(buds, replies, key, original)


def restore(buds, replies, key, original):
    print("Restoring on exit", key, original, flush=True)
    write_code, write_body = change(key, original)
    buds.sendall(encode(write_code, 193, write_body))
    time.sleep(1.8)
    code, body = READ[key]
    buds.sendall(encode(code, 194, body))
    expiry = time.monotonic() + 3
    while time.monotonic() < expiry:
        try:
            data = buds.recv(2048)
        except TimeoutError:
            continue
        if not data:
            break
        for cmd, seq, payload in replies.feed(data):
            if cmd == code | 0x8000 and seq == 194:
                # Only the explicit readback may establish successful restoration.
                r = Report()
                r.apply(cmd, payload)
                if getattr(r, key) != original:
                    raise RuntimeError("Check restoration manually")
                print("CONFIRMED RESTORED", key, original, flush=True)
                return
    raise RuntimeError("Could not confirm original setting")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--allow-brief-test", action="store_true")
    parser.add_argument("--stop-file", type=Path, required=True)
    args = parser.parse_args()
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", 21853))
        listener.listen(1)
        listener.settimeout(90)
        print("Waiting for emulator", flush=True)
        link, _ = listener.accept()
        with link:
            link.settimeout(4)
            device = winlink.paired()
            if not device or not device.connected:
                raise RuntimeError("Paired buds disconnected")
            with winlink.connect_control(device.address) as control:
                print("Control link connected", flush=True)
                control.settimeout(2)
                relay(link, control, args.allow_brief_test, args.stop_file)
        print("Relay closed", flush=True)
