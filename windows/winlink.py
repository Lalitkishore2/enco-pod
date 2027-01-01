"""Local Win32 access. Only inspect authenticated, cached Classic audio records."""

import asyncio
import ctypes as c
import socket
import struct
import uuid
from ctypes import wintypes as w
from dataclasses import dataclass

MODEL = "OPPO Enco Buds3 Pro+"
SERVICE = uuid.UUID("0000079a-d102-11e1-9b23-00025b00a5a5")
bt = c.WinDLL("bthprops.cpl", use_last_error=True)
cfg = c.WinDLL("cfgmgr32.dll")
ws = c.WinDLL("ws2_32")


class Info(c.Structure):
    _fields_ = [
        ("size", w.DWORD),
        ("address", c.c_uint64),
        ("cod", w.DWORD),
        ("connected", w.BOOL),
        ("remembered", w.BOOL),
        ("authenticated", w.BOOL),
        ("seen", w.WORD * 8),
        ("used", w.WORD * 8),
        ("name", c.c_wchar * 248),
    ]


class Params(c.Structure):
    _fields_ = [
        ("size", w.DWORD),
        ("authenticated", w.BOOL),
        ("remembered", w.BOOL),
        ("unknown", w.BOOL),
        ("connected", w.BOOL),
        ("inquiry", w.BOOL),
        ("timeout", w.BYTE),
        ("radio", w.HANDLE),
    ]


@dataclass(frozen=True)
class Device:
    address: int
    connected: bool
    name: str
    endpoint: str = ""
    ambiguous: bool = False

    @property
    def key(self):
        return f"out:{self.endpoint}" if self.endpoint else f"bt:{self.address}"

    @property
    def enco(self):
        return bool(
            self.address
            and not self.endpoint
            and self.name.casefold() == MODEL.casefold()
        )

    @property
    def endpoint_names(self) -> set[str]:
        # A Windows profile suffix may also be part of another pair's real name.
        name = self.name.casefold()
        return {
            name,
            f"{name} stereo",
            f"{name} hands-free",
            f"{name} hands-free ag audio",
        }

    def matches(self, endpoint_id: str, title: str) -> bool:
        if not self.connected or self.ambiguous:
            return False
        if self.endpoint:
            return endpoint_id == self.endpoint
        # Match complete Windows label components. “Buds” must not select “Buds Pro”.
        title = title.strip().casefold()
        return title == self.name.casefold() or any(
            title.endswith(f"({name})") for name in self.endpoint_names
        )


bt.BluetoothFindFirstDevice.restype = w.HANDLE
bt.BluetoothFindFirstDevice.argtypes = (c.POINTER(Params), c.POINTER(Info))
bt.BluetoothFindNextDevice.argtypes = (w.HANDLE, c.POINTER(Info))
bt.BluetoothFindDeviceClose.argtypes = (w.HANDLE,)
ws.connect.argtypes = (c.c_size_t, c.c_void_p, c.c_int)


def paired_audio() -> list[Device]:
    d, p = Info(c.sizeof(Info)), Params(c.sizeof(Params), True)
    handle = bt.BluetoothFindFirstDevice(c.byref(p), c.byref(d))
    if not handle:
        if c.get_last_error() not in (0, 259, 1168):
            raise c.WinError(c.get_last_error())
        return []
    matches = []
    try:
        while True:
            name = d.name.strip()
            # Audio/Video major class or the Audio service bit, even for no-name buds.
            if (
                d.address
                and d.authenticated
                and (
                    d.cod & 0x1F00 == 0x0400
                    or d.cod & 0x200000
                    or name.casefold() == MODEL.casefold()
                )
            ):
                matches.append(
                    Device(d.address, bool(d.connected), name or "Bluetooth audio")
                )
            if not bt.BluetoothFindNextDevice(handle, c.byref(d)):
                break
    finally:
        bt.BluetoothFindDeviceClose(handle)
    return sorted(
        matches, key=lambda d: (not d.connected, d.name.casefold(), d.address)
    )


def paired() -> Device | None:
    """The separate lab relay must never select a generic device."""
    matches = [d for d in paired_audio() if d.enco]
    live = [d for d in matches if d.connected]
    if len(live) > 1:
        raise OSError("Multiple pairs are connected. Disconnect one pair.")
    return next(iter(live or matches), None)


def selected_pair(key: str) -> Device | None:
    devices = paired_audio()
    if key:
        chosen = next((d for d in devices if d.key == key), None)
    else:
        live = [d for d in devices if d.connected] or devices
        choices = [d for d in live if d.enco] or live
        chosen = choices[0] if len(choices) == 1 else None
    if chosen and any(
        d.address != chosen.address
        and d.connected
        and not d.endpoint_names.isdisjoint(chosen.endpoint_names)
        for d in devices
    ):
        return Device(chosen.address, chosen.connected, chosen.name, ambiguous=True)
    return chosen


def endpoint_id(address: int) -> str | None:
    # The battery property is under the hands-free child, not the parent devnode.
    size = w.ULONG()
    if cfg.CM_Get_Device_ID_List_SizeW(c.byref(size), "BTHENUM", 1):
        return None
    ids = c.create_unicode_buffer(size.value)
    if cfg.CM_Get_Device_ID_ListW("BTHENUM", ids, size, 1):
        return None
    for path in ids[:].split("\0"):
        if (
            path.upper().startswith("BTHENUM\\{0000111E-")
            and f"&{address:012X}_" in path.upper()
        ):
            return path
    return None


def cached_level(address: int) -> int | None:
    node = w.DWORD()
    path = endpoint_id(address)
    if not path or cfg.CM_Locate_DevNodeW(c.byref(node), path, 0):
        return None
    key = uuid.UUID("104ea319-6ee2-4701-bd47-8ddbf425bbe5").bytes_le + struct.pack(
        "<I", 2
    )
    kind, length, level = w.ULONG(), w.ULONG(1), c.c_ubyte()
    result = cfg.CM_Get_DevNode_PropertyW(
        node, key, c.byref(kind), c.byref(level), c.byref(length), 0
    )
    if result == 0 and length.value == 1 and level.value <= 100:
        return level.value
    return None


def connect_control(address: int) -> socket.socket:
    if not any(d.address == address and d.connected and d.enco for d in paired_audio()):
        raise OSError("The selected Enco pair is unavailable.")
    # A zero port asks WinSock for the RFCOMM channel of this UUID only.
    endpoint = struct.pack("<HQ16sI", socket.AF_BLUETOOTH, address, SERVICE.bytes_le, 0)
    channel = socket.socket(
        socket.AF_BLUETOOTH, socket.SOCK_STREAM, socket.BTPROTO_RFCOMM
    )
    try:
        if ws.connect(channel.fileno(), endpoint, len(endpoint)):
            raise c.WinError(ws.WSAGetLastError())
        channel.settimeout(0.12)
        return channel
    except BaseException:
        channel.close()
        raise


async def pause_current(guard=None) -> bool:
    from winrt.windows.media.control import (
        GlobalSystemMediaTransportControlsSessionManager as Manager,
    )
    from winrt.windows.media.control import (
        GlobalSystemMediaTransportControlsSessionPlaybackStatus as Status,
    )

    manager = await Manager.request_async()
    session = manager.get_current_session()
    if not session or session.get_playback_info().playback_status != Status.PLAYING:
        return False
    if guard is not None and (
        not session.get_playback_info().controls.is_pause_enabled
        or not guard(session.source_app_user_model_id)
    ):
        return False
    return await session.try_pause_async()


def pause(guard=None) -> bool:
    return asyncio.run(pause_current(guard))
