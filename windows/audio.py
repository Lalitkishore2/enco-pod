"""User-initiated Windows route changes and volume for the selected output."""

import ctypes as c
from ctypes import wintypes as w
from dataclasses import dataclass

import psutil
from comtypes import COMError
from pycaw.constants import ERole
from pycaw.pycaw import AudioUtilities

from winlink import Device

ERRORS = (OSError, AttributeError, ValueError, COMError, TypeError)
ROLES = (ERole.eConsole, ERole.eMultimedia, ERole.eCommunications)


@dataclass(frozen=True)
class Port:
    name: str
    id: str
    capture: bool


def selected_output(endpoint: str):
    """An explicitly chosen Windows endpoint works even on LE-only headsets."""
    try:
        raw = AudioUtilities.GetDeviceEnumerator().GetDevice(endpoint)
        if raw.GetState() == 1 and AudioUtilities.GetEndpointDataFlow(endpoint, 1) == 0:
            speaker = AudioUtilities.CreateDevice(raw)
            return Device(0, True, speaker.FriendlyName or "Windows audio", endpoint)
    except ERRORS:
        pass
    return Device(0, False, "Windows audio", endpoint)


def routes():
    return [
        Port(
            d.FriendlyName or "Audio endpoint",
            d.id,
            AudioUtilities.GetEndpointDataFlow(d.id, 1) == 1,
        )
        for d in AudioUtilities.GetAllDevices(device_state=1)
    ]


def defaults():
    enumerator = AudioUtilities.GetDeviceEnumerator()
    result = {}
    for direction in (0, 1):
        for role in ROLES:
            try:
                result[direction, role] = enumerator.GetDefaultAudioEndpoint(
                    direction, role.value
                ).GetId()
            except ERRORS:
                pass
    return result


def apply(changes, original):
    changed = {}
    try:
        for key, endpoint_id in changes.items():
            if key in original and original[key] != endpoint_id:
                changed[key] = original[key]
                AudioUtilities.SetDefaultDevice(endpoint_id, [key[1]])
        after = defaults()
        # A simultaneous reconnect can change a role that was already correct.
        # Validate the full request, but only roll back our own writes.
        if any(after.get(key) != value for key, value in changes.items()):
            raise OSError("Windows didn’t confirm the route.")
    except ERRORS as exc:
        restored = True
        for key, old_id in reversed(changed.items()):
            try:
                AudioUtilities.SetDefaultDevice(old_id, [key[1]])
            except ERRORS:
                restored = False
        message = "Windows couldn’t switch. Check Sound settings."
        if not restored:
            message = "Some defaults may have changed. Check Sound settings."
        raise OSError(message) from exc
    return changed


def profile_output(ports: list[Port], device: Device, calls: bool) -> Port | None:
    """Choose a unique endpoint without using a call-only path for music."""
    outputs = [p for p in ports if not p.capture and device.matches(p.id, p.name)]
    # A single modern endpoint can switch profiles. Older drivers expose a
    # separate hands-free endpoint, sometimes even when stereo is disconnected.
    if calls and len(outputs) == 1:
        return outputs[0]
    matched = [p for p in outputs if ("hands-free" in p.name.casefold()) == calls]
    return matched[0] if len(matched) == 1 else None


def use_route(mic_id: str | None, calls: bool, device: Device):
    ports = routes()
    output = profile_output(ports, device, calls)
    if output is None:
        raise OSError(
            "Select one matching playback output. Music requires a non-hands-free output."
        )
    targets = {(0, role): output.id for role in ROLES}
    if calls or mic_id is not None:
        inputs = [
            p
            for p in ports
            if p.capture and p.id == mic_id and device.matches(p.id, p.name) == calls
        ]
        if len(inputs) != 1:
            raise OSError("Connect your device and choose an available microphone.")
        targets.update({(1, role): mic_id for role in ROLES})
    before = defaults()
    if not targets.keys() <= before.keys():
        raise OSError("A required Windows audio default is unavailable.")
    return apply(targets, before)


def restore(previous):
    online = {p.id for p in routes()}
    if not set(previous.values()).issubset(online):
        raise OSError("A previous audio device is offline. Reconnect it first.")
    before = defaults()
    if not set(previous).issubset(before):
        raise OSError("An audio role is unavailable. Check Sound settings.")
    apply(previous, before)


def output_volume(device: Device, value: int | None = None):
    speaker = AudioUtilities.GetSpeakers()
    if not speaker or not device.matches(speaker.id, speaker.FriendlyName or ""):
        return None
    volume = speaker.EndpointVolume
    if value is not None:
        volume.SetMasterVolumeLevelScalar(min(100, max(0, value)) / 100, None)
    return round(volume.GetMasterVolumeLevelScalar() * 100)


def default_output(device: Device):
    try:
        endpoint = AudioUtilities.GetSpeakers()
        if endpoint and device.matches(endpoint.id, endpoint.FriendlyName or ""):
            return endpoint.id
    except ERRORS:
        pass
    return None


def app_identity(pid):
    """Match the Windows media player's app ID to a Core Audio process."""
    kernel = c.WinDLL("kernel32")
    kernel.OpenProcess.argtypes = (w.DWORD, w.BOOL, w.DWORD)
    kernel.OpenProcess.restype = w.HANDLE
    kernel.GetApplicationUserModelId.argtypes = (w.HANDLE, c.POINTER(w.DWORD), w.LPWSTR)
    kernel.CloseHandle.argtypes = (w.HANDLE,)
    handle = kernel.OpenProcess(0x1000, False, pid)  # PROCESS_QUERY_LIMITED_INFORMATION
    if not handle:
        return None
    try:
        buf = c.create_unicode_buffer(256)
        length = w.DWORD(len(buf))
        if kernel.GetApplicationUserModelId(handle, c.byref(length), buf) == 0:
            return buf.value
    finally:
        kernel.CloseHandle(handle)
    return None


def source_on_output(endpoint, source, device):
    """Decline if Windows cannot link this player to the active default endpoint."""
    if not endpoint or not source or default_output(device) != endpoint:
        return False
    wanted = source.casefold()
    for session in AudioUtilities.GetAllSessions():
        if session.State != 1 or not session.ProcessId:
            continue
        try:
            if (app_identity(session.ProcessId) or "").casefold() == wanted:
                return default_output(device) == endpoint
            process = session.Process
            if process and wanted in (
                process.name().casefold(),
                process.exe().casefold(),
            ):
                return default_output(device) == endpoint
        except (psutil.Error, OSError):
            continue
    return False
