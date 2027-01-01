"""Run with python -m unittest -v. Offline fixtures and Qt offscreen only."""

import ctypes
import os
import struct
import time
import unittest
from ctypes import wintypes as w
from dataclasses import replace
from itertools import product
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
from unittest.mock import AsyncMock, Mock, patch

os.environ["QT_QPA_PLATFORM"] = "offscreen"
from PySide6.QtCore import QPoint, QSettings, Qt
from PySide6.QtTest import QTest
from PySide6.QtWidgets import QApplication

import audio
import lab_relay
import winlink
from app import Flyout, PresetDialog, Shortcuts
from design import theme
from equalizer import LIBRARY_KEY, SHAPES, curve_label, load_library, project
from link import EditPreset, Monitor, Session, Status
from protocol import MODEL_ID, Custom, Decoder, Report, customs, encode


def frame(code, hex_data, seq=1):
    payload = bytes.fromhex(hex_data)
    return (
        struct.pack("<BBHHBH", 0xAA, len(payload) + 7, 0, code, seq, len(payload))
        + payload
    )


def model():
    info = Report()
    info.apply(0x8100, bytes.fromhex("00 ff ff ff ff ff"))
    info.apply(0x8103, bytes.fromhex("00 10 A0 06"))
    info.apply(0x8105, b"\x00\x031,2,123,2,2,123,3,2,101")
    info.apply(0x8106, bytes.fromhex("00 03 01 5A 02 57 03 B4"))
    info.apply(0x810C, bytes.fromhex("00 01 01 01 00"))
    info.apply(0x810C, bytes.fromhex("00 02 01 05"))
    info.apply(0x810D, bytes.fromhex("00 02 06 00 11 01"))
    info.apply(0x810F, bytes.fromhex("00 02"))
    info.apply(
        0x8108, bytes.fromhex("00 05 01010101 01010206 02010100 02010311 0406021D")
    )
    return info


def actual_session():
    # Firmware 110.110.100. Omit host names, addresses and product data after the ID.
    s = Session(1, Mock(), Mock())
    replies = (
        (0x8100, "00 ff 25 52 ea 45 14"),
        (0x8103, "00 10 a0 06"),
        (0x8106, "00 03 01 32 02 32 03 01"),
        (0x8200, "00 02 02 01"),
        (0x810C, "00 01 01 01"),
        (0x810C, "00 02 01 03"),
        (0x810F, "00 00"),
        (
            0x8108,
            (
                "00 0a 02010101 02010206 02010311 02010408 0201060b "
                "01010101 01010205 01010303 01010408 0101060c"
            ),
        ),
        (0x810D, "00 05 0b 00 11 01 06 00 1b 00 00 00"),
        (0x8122, "00 00"),
    )
    s.receive(
        b"".join(frame(code, data, n) for n, (code, data) in enumerate(replies, 1))
    )
    return s


# Enco Buds3 Pro+ readback, firmware 110.110.100. Three separate slots share a title.
THREE_SLOTS = bytes.fromhex(
    "000300fa0607054d79204551063e00fafa00fae803faa00ffa401ffa803efa00fa0608054d79204551063e0004fa0002e80300a00fff401f00803e0101fa0609054d79204551063e00fffa0000e80300a00f02401f03803e02"
)


class Frames(unittest.TestCase):
    def test_every_easy_level_with_all_hardware_band_combinations(self):
        # Run the actual editor method without repainting Qt 30,927 times.
        class Probe:
            group_indices = PresetDialog.group_indices
            group_gain = PresetDialog.group_gain
            adjust_group = PresetDialog.adjust_group
            preset = Custom()
            simple = [(None, SimpleNamespace(isSliderDown=lambda: False))] * 3

            def remember(self):
                pass

            def set_levels(self, values):
                self.preset = replace(self.preset, levels=values)

        probe = Probe()
        runs = 0
        gains = range(-6, 7)
        for key in range(3):
            indices = probe.group_indices(key)
            for values in product(gains, repeat=len(indices)):
                source = [-3, 2, 0, 4, -1, 5]
                for index, value in zip(indices, values, strict=True):
                    source[index] = value
                for target in gains:
                    probe.preset = Custom(levels=tuple(source))
                    probe.adjust_group(key, target)
                    self.assertEqual(probe.group_gain(indices), target)
                    for i, result in enumerate(probe.preset.levels):
                        if i in indices:
                            self.assertIn(result, gains)
                        else:
                            self.assertEqual(result, source[i])
                    runs += 1
        self.assertEqual(runs, 30927)

    def test_curve_labels_do_not_rename_a_saved_slot(self):
        flat = Custom(id=7, levels=(-6,) * 6)
        detail = Custom(id=9, levels=SHAPES["Detail"])
        self.assertEqual(curve_label(flat), "Flat -6 dB")
        self.assertEqual(curve_label(detail), "Detail")
        self.assertEqual(detail.name, "My EQ")
        self.assertEqual(curve_label(replace(detail, name="Film")), "Film")
        self.assertEqual(
            curve_label(replace(detail, bands=(80, 250, 1000, 4000, 8000, 16000))),
            "My EQ",
        )

    def test_pro_plus_three_same_name_slots_and_selected_eq(self):
        r = actual_session().report
        r.apply(0x810F, b"\x00\x09")
        self.assertEqual(r.eq, 9)
        r.apply(0x8122, THREE_SLOTS)
        self.assertEqual([p.id for p in r.custom], [7, 8, 9])
        self.assertEqual([p.name for p in r.custom], ["My EQ"] * 3)
        self.assertEqual(r.custom[0].levels, (-6,) * 6)
        self.assertEqual(r.custom[1].levels, SHAPES["Bass"])
        self.assertEqual(r.custom[2].levels, SHAPES["Detail"])
        self.assertEqual([p.selected for p in r.custom], [False, False, True])
        for p in r.custom:
            command, body = r.command("custom", p)
            self.assertEqual(command, 0x418)
            self.assertEqual(body[:4], bytes([2, 250, 6, p.id]))
            self.assertEqual(
                replace(p, levels=SHAPES["Cinema"]).serialize(r.custom)[3], p.id
            )
        with self.assertRaises(ValueError):
            Custom().serialize(r.custom[:2])
        with self.assertRaises(ValueError):
            replace(r.custom[0], name="my eq").serialize(r.custom)
        self.assertIsNone(customs(THREE_SLOTS[1:5] + b"\x0a" + THREE_SLOTS[6:]))
        r.apply(0x810F, b"\x00\x0a")
        self.assertIsNone(r.eq)

    def test_buds3_pro_plus_profile(self):
        s = actual_session()
        r = s.report
        self.assertEqual(r.model, MODEL_ID)
        self.assertEqual(r.battery, {1: (50, False), 2: (50, False), 3: (1, False)})
        self.assertEqual((r.noise, r.hold, r.eq, r.game, r.dual), (1, 3, 0, 0, 1))
        self.assertEqual(r.offered, (1,))
        self.assertIn((0x205, b"\1\1"), s.reads)
        self.assertEqual(r.custom, ())
        self.assertEqual(len(r.touch), 10)
        for name in ("noise", "hold", "game", "dual", "touch", "eq", "custom"):
            self.assertTrue(r.can(name), name)
        # Editing a supported action must retain both uneditable hold records.
        cmd, payload = r.command("touch", (r.touch[1], 17))
        self.assertEqual(cmd, 0x401)
        expected = bytearray(b"\x0a" + b"".join(r.touch))
        expected[8] = 17
        self.assertEqual(payload, expected)

    @patch("lab_relay.time.sleep")
    def test_lab_emergency_restore_needs_readback(self, _):
        buds = Mock()
        buds.recv.return_value = frame(0x810C, "00 01 01 01", 194)
        with patch("builtins.print"):
            lab_relay.restore(buds, Decoder(), "noise", 1)
            self.assertEqual(
                buds.sendall.call_args_list[0].args, (encode(0x404, 193, b"\1\1\1"),)
            )
            self.assertEqual(
                buds.sendall.call_args_list[1].args, (encode(0x10C, 194, b"\1\1"),)
            )
            for invalid in ("0e", "00 02 01 01", "00 01 01 02"):
                with self.subTest(payload=invalid), self.assertRaises(RuntimeError):
                    buds.recv.return_value = frame(0x810C, invalid, 194)
                    lab_relay.restore(buds, Decoder(), "noise", 1)

    def test_allowed(self):
        self.assertEqual(encode(0x100, 1).hex(), "aa0700000001010000")
        with self.assertRaises(ValueError):
            encode(0x302, 1)

    def test_stream(self):
        decoder = Decoder()
        data = (
            b"junk\xaa\x02"
            + frame(0x8106, "00 01 01 4A")
            + encode(0x401, 5, b"x" * 130)
        )
        messages = [item for byte in data for item in decoder.feed(bytes([byte]))]
        self.assertEqual(messages, [(0x8106, 1, b"\0\1\1J"), (0x401, 5, b"x" * 130)])

    def test_slicing(self):
        decoder = Decoder()
        chunks = bytes.fromhex(
            "AA 07 01 00 00 06 81 01 04 AA 08 03 00 01 00 00 01 01 4A"
        )
        self.assertEqual(list(decoder.feed(chunks)), [(0x8106, 1, b"\0\1\1J")])

    def test_unknown_and_partial(self):
        r = model()
        r.apply(0x204, b"\1\1\1\xff")
        self.assertEqual(r.battery, {2: (87, False), 3: (52, True)})
        r.apply(0x8106, b"\0\1\2\x64")
        self.assertEqual(r.battery, {2: (100, False)})
        r.apply(0x8106, b"\0\1\4\x55")
        self.assertEqual(r.battery, {2: (100, False)})
        self.assertEqual(r.firmware, "123.123.101")

    def test_forbid_writes(self):
        for r in (Report(), Report(model=MODEL_ID, capabilities=0xFFFF)):
            with self.assertRaises(ValueError):
                r.command("game", 1)
        r = model()
        r.model = 123
        for name in ("noise", "ring", "eq", "game", "dual", "hold"):
            with self.assertRaises(ValueError):
                r.command(name, 1)
        r.model = None
        self.assertEqual(r.command("noise", 4), (0x404, b"\1\1\4"))
        r.capabilities = 0
        self.assertFalse(r.can("noise"))

    def test_control_bytes(self):
        r = model()
        self.assertEqual(r.command("game", 1), (0x403, b"\6\1"))
        self.assertEqual(r.command("dual", 0), (0x403, b"\x11\0"))
        self.assertEqual(r.command("noise", 2), (0x404, b"\1\1\2"))
        self.assertEqual(r.command("hold", 5), (0x404, b"\2\1\5"))
        self.assertEqual(r.command("eq", 1), (0x406, b"\1"))
        self.assertEqual(r.command("ring", 0), (0x400, b"\0"))
        self.assertEqual(
            r.command("touch", (r.touch[1], 17)),
            (0x401, bytes.fromhex("05 01010101 01010211 02010100 02010311 0406021D")),
        )
        with self.assertRaises(ValueError):
            r.command("touch", (r.touch[0], 17))

    def test_pushes(self):
        r = model()
        r.apply(0x204, b"\3\1\1\4")
        self.assertEqual(r.noise, 4)
        r.apply(0x503, b"\1\6\1")
        self.assertEqual((r.game, r.dual), (1, 1))
        r.apply(
            0x8112, bytes.fromhex("00 01 01 02 03 04 05 06 07 02 04 04 50 4F 43 4F")
        )
        self.assertEqual(r.devices, ("POCO (playing)",))

    def test_require_matching_custom_readback(self):
        s = actual_session()
        s.channel = Mock()
        s.reads.clear()
        p = Custom(name="Bass", levels=SHAPES["Bass"])
        s.requests.put(("custom", p))
        s.step(time.monotonic())
        ack = s.pending.sequence
        s.receive(frame(0x8418, "00 04", ack))
        body = b"\x01\x01\xfa\x06\x04" + p.serialize(())[4:]
        s.receive(frame(0x506, body.hex(), 42))
        self.assertIsNotNone(s.pending)
        s.step(time.monotonic() + 1)
        check = s.pending.check_seq
        s.receive(frame(0x8122, "00" + body.hex(), check + 1))
        self.assertIsNone(s.report.confirmed_custom)
        s.receive(frame(0x8122, "00" + body.hex(), check))
        self.assertIsNone(s.report.confirmed_custom)
        s.step(time.monotonic() + 1.5)
        self.assertEqual(s.channel.sendall.call_args.args[0], encode(0x10F, s.seq))
        s.receive(frame(0x810F, "0004", s.seq))
        self.assertIsNone(s.pending)
        self.assertEqual(s.report.confirmed_custom, p)

    def test_selected_slot_never_overrides_a_different_active_eq(self):
        r = actual_session().report
        r.apply(0x810F, b"\0\2")
        r.apply(0x8122, THREE_SLOTS)
        self.assertEqual(r.eq, 2)
        self.assertEqual(r.active_eq, 2)
        r.apply(0x810F, b"\0\7")
        self.assertIsNone(r.active_eq)
        r.apply(0x810F, b"\0\11")
        self.assertEqual(r.active_eq, 9)

    def test_custom_requires_fresh_active_id_after_verified_slot(self):
        for bad in (
            "wrong id",
            "stale seq",
            "different slot",
            "declined",
            "flat preset",
        ):
            with self.subTest(case=bad):
                s = actual_session()
                s.channel = Mock()
                s.reads.clear()
                s.report.apply(0x810F, b"\0\11")
                s.report.apply(0x8122, THREE_SLOTS)
                p = s.report.custom[-1]
                s.requests.put(("custom", EditPreset(p, p)))
                s.step(time.monotonic())
                s.step(time.monotonic() + 1)
                s.receive(frame(0x8122, THREE_SLOTS.hex(), s.pending.check_seq))
                self.assertIsNotNone(s.pending)
                s.step(time.monotonic() + 1.5)
                if bad == "different slot":
                    s.receive(frame(0x506, "00", 1))
                s.receive(
                    frame(
                        0x810F,
                        {
                            "wrong id": "0008",
                            "declined": "01",
                            "flat preset": "0000",
                        }.get(bad, "0009"),
                        s.seq - (bad == "stale seq"),
                    )
                )
                self.assertIsNone(s.report.confirmed_custom)

    def test_malformed_custom_readback_never_reuses_a_push(self):
        for raw in ("00", "0000", "0001", "01"):
            s = actual_session()
            s.channel = Mock()
            s.reads.clear()
            p = Custom(name="Voice", levels=SHAPES["Voices"])
            s.requests.put(("custom", p))
            s.step(time.monotonic())
            body = b"\x01\x01\xfa\x06\x04" + p.serialize(())[4:]
            s.receive(frame(0x506, body.hex(), 45))
            s.step(time.monotonic() + 1)
            s.receive(frame(0x8122, raw, s.pending.check_seq))
            self.assertIsNone(s.report.confirmed_custom, raw)

    def test_explicit_create_id_and_gain_limits_must_match(self):
        for head in ("01 01 fa 06 05", "01 01 fb 05 04"):
            s = actual_session()
            s.channel = Mock()
            s.reads.clear()
            p = Custom(name="Cinema", levels=SHAPES["Cinema"])
            s.requests.put(("custom", p))
            s.step(time.monotonic())
            s.receive(frame(0x8418, "00 04", s.pending.sequence))
            s.step(time.monotonic() + 1)
            body = bytes.fromhex(head) + p.serialize(())[4:]
            s.receive(frame(0x8122, "00" + body.hex(), s.pending.check_seq))
            self.assertIsNone(s.report.confirmed_custom)

    def test_slot_changed_while_queued_is_never_overwritten(self):
        s = actual_session()
        s.channel = Mock()
        before = Custom(id=4)
        s.report.custom = (replace(before, name="Updated"),)
        s.requests.put(("custom", EditPreset(before, replace(before, name="Stale"))))
        s.step(time.monotonic())
        s.channel.sendall.assert_not_called()
        self.assertIn("changed", s.toast.call_args.args[0])

    def test_reactivate_requires_matching_selected_list_entry(self):
        s = actual_session()
        s.channel = Mock()
        c = Custom(id=4, name="Focus")
        s.report.custom = (c,)
        s.requests.put(("custom", EditPreset(c, c)))
        s.step(time.monotonic())
        self.assertEqual(
            s.channel.sendall.call_args.args[0],
            encode(0x418, s.pending.sequence, c.serialize((c,))),
        )
        s.step(time.monotonic() + 1)
        check = s.pending.check_seq
        for selected in (0, 1):
            body = bytes((1, selected)) + c.serialize((c,))[1:]
            s.receive(frame(0x8122, "00" + body.hex(), check))
            self.assertIsNone(s.report.confirmed_custom)
        s.step(time.monotonic() + 1.5)
        s.receive(frame(0x810F, "0004", s.seq))
        self.assertEqual(s.report.confirmed_custom, c)
        self.assertEqual(s.report.eq, 4)

    def test_interpolate_and_validate_saved_profiles(self):
        target = Custom(
            bands=(31, 62, 125, 250, 1000, 8000, 16000, 20000), low=-3, high=3
        )
        self.assertEqual(
            project(Custom().bands, SHAPES["Bass"], target), (3, 3, 3, 2, 0, 0, 1, 1)
        )
        self.assertEqual(
            load_library('{"Bad":[[100,50],[1,1]],"Bad gain":[[62],[7]]}'), {}
        )
        self.assertEqual(load_library("{broken"), {})

    def test_conditional_custom_eq(self):
        r = model()
        with self.assertRaises(ValueError):
            r.command("custom", Custom())
        r.apply(0x8122, b"\0\0")
        self.assertEqual(r.custom, ())
        cmd, body = r.command("custom", Custom())
        self.assertEqual(cmd, 0x418)
        self.assertEqual(body[:5], bytes.fromhex("01 FA 06 00 05"))
        example = bytes.fromhex("01 01 FA 06 04") + body[4:]
        r.apply(0x506, example)
        self.assertEqual(r.custom, (Custom(id=4),))
        self.assertEqual(r.command("custom", r.custom[0])[1][0], 2)
        self.assertIsNone(customs(example[:-1]))
        with self.assertRaises(ValueError):
            r.command("custom", Custom(levels=(55,) * 6))

    def test_ack_does_not_change_reading(self):
        s = Session(1, Mock(), Mock())
        s.channel = Mock()
        s.report = model()
        s.requests.put(("game", 1))
        s.step(time.monotonic())
        s.receive(frame(0x8403, "00"))
        self.assertIsNotNone(s.pending)
        self.assertEqual(s.report.game, 0)
        s.receive(frame(0x204, "05 01"))
        self.assertIsNone(s.pending)
        self.assertEqual(s.report.game, 1)

    def test_handshake_requests_only_advertised_capabilities(self):
        s = Session(1, Mock(), Mock())
        s.receive(frame(0x8100, "00 22 01"))
        requests = set(s.reads)
        self.assertIn((0x10C, b"\1\1"), requests)
        self.assertNotIn((0x10F, b""), requests)
        self.assertNotIn((0x108, b""), requests)
        self.assertFalse(s.report.can("noise"))
        s.receive(frame(0x810C, "00 01 01 02"))
        self.assertTrue(s.report.can("noise"))
        s.receive(frame(0x8103, "00 50 A8 06"))
        self.assertFalse(s.report.can("noise"))
        s.receive(frame(0x8103, "00 10 A0 06"))
        self.assertFalse(s.report.can("noise"))

    def test_unrelated_update_cannot_confirm(self):
        s = Session(1, Mock(), Mock())
        s.channel = Mock()
        s.report = model()
        s.requests.put(("noise", 1))
        s.step(time.monotonic())
        s.receive(frame(0x204, "01 01 01 4A"))
        self.assertIsNotNone(s.pending)
        s.receive(frame(0x810C, "00 01 01 01"))
        self.assertIsNone(s.pending)

    def test_nonzero_ack_discards_change(self):
        s = Session(1, Mock(), Mock())
        s.channel = Mock()
        s.report = model()
        s.requests.put(("noise", 4))
        s.step(time.monotonic())
        s.receive(frame(0x8404, "0e"))
        self.assertIsNone(s.pending)
        self.assertEqual(s.report.noise, 1)
        s.toast.assert_called_once()

    def test_timed_stop(self):
        s = Session(1, Mock(), Mock())
        s.channel = Mock()
        s.report = model()
        s.requests.put(("ring", 1))
        t = time.monotonic()
        s.step(t)
        s.step(t + 5.1)
        self.assertEqual(
            s.channel.sendall.call_args_list[1].args[0], encode(0x400, 2, b"\0")
        )
        self.assertFalse(s.ring_until)

    def test_routes_and_restore(self):
        mic, buds, calls = "other mic", "buds", "buds mic"
        ports = [
            audio.Port("Microphone", mic, True),
            audio.Port("Headphones (OPPO Enco Buds3 Pro+)", buds, False),
            audio.Port("Headset (OPPO Enco Buds3 Pro+)", calls, True),
        ]
        original = {
            (flow, role): "speakers" if flow == 0 else calls
            for flow in (0, 1)
            for role in audio.ROLES
        }
        target = {
            (flow, role): buds if flow == 0 else mic
            for flow in (0, 1)
            for role in audio.ROLES
        }
        with (
            patch.object(audio, "routes", return_value=ports),
            patch.object(audio, "defaults", side_effect=[original, target]),
            patch.object(audio.AudioUtilities, "SetDefaultDevice") as setter,
        ):
            previous = audio.use_route(mic, False, OPPO)
            self.assertEqual(previous, original)
            self.assertEqual(setter.call_count, 6)
            with self.assertRaises(OSError):
                audio.restore(previous)

    def test_music_does_not_route_to_a_hands_free_only_device(self):
        for suffix in ("Hands-Free", "Hands-Free AG Audio"):
            ports = [
                audio.Port(f"Headset Earphone (TWS i12 {suffix})", "call", False),
                audio.Port("Microphone", "pc", True),
            ]
            with (
                patch.object(audio, "routes", return_value=ports),
                patch.object(
                    audio,
                    "defaults",
                    return_value={
                        (direction, role): "old"
                        for direction in (0, 1)
                        for role in audio.ROLES
                    },
                ),
                patch.object(audio, "apply", return_value={}) as apply,
            ):
                with self.assertRaisesRegex(OSError, "hands-free"):
                    audio.use_route("pc", False, winlink.Device(17, True, "TWS i12"))
                apply.assert_not_called()

    def test_sleep_requires_active_media_on_same_endpoint(self):
        player = Mock(ProcessId=77, State=1)
        player.Process.name.return_value = "testplayer.exe"
        player.Process.exe.return_value = r"C:\apps\testplayer.exe"
        with (
            patch.object(audio, "default_output", return_value="buds") as route,
            patch.object(audio.AudioUtilities, "GetAllSessions", return_value=[player]),
            patch("audio.app_identity", return_value="Studio!Player"),
        ):
            for source in (
                "TestPlayer.exe",
                "Studio!Player",
                r"C:\apps\testplayer.exe",
            ):
                self.assertTrue(audio.source_on_output("buds", source, OPPO))
            self.assertFalse(audio.source_on_output("buds", "other.exe", OPPO))
            player.State = 0
            self.assertFalse(audio.source_on_output("buds", "testplayer.exe", OPPO))
            player.State = 1
            route.side_effect = ["buds", "speakers"]
            self.assertFalse(audio.source_on_output("buds", "testplayer.exe", OPPO))

    def test_timer_pause_respects_player_and_controls(self):
        from winrt.windows.media.control import (
            GlobalSystemMediaTransportControlsSessionPlaybackStatus as Playback,
        )

        import winlink

        manager = Mock()
        session = manager.get_current_session.return_value
        session.source_app_user_model_id = "player.exe"
        session.try_pause_async = AsyncMock(return_value=True)
        info = session.get_playback_info.return_value
        with patch(
            "winrt.windows.media.control.GlobalSystemMediaTransportControlsSessionManager"
        ) as cls:
            cls.request_async = AsyncMock(return_value=manager)
            info.playback_status = Playback.PAUSED
            self.assertFalse(winlink.pause(lambda source: True))
            info.playback_status = Playback.PLAYING
            info.controls.is_pause_enabled = False
            self.assertFalse(winlink.pause(lambda source: True))
            info.controls.is_pause_enabled = True
            self.assertFalse(winlink.pause(lambda source: False))
            session.try_pause_async.assert_not_called()
            self.assertTrue(winlink.pause(lambda source: source == "player.exe"))
            session.try_pause_async.assert_awaited_once()

    def test_restore_on_partial_failure(self):
        role = audio.ERole.eConsole
        before = {(0, role): "out", (1, role): "mic"}
        target = {(0, role): "buds", (1, role): "earbud mic"}
        with patch.object(
            audio.AudioUtilities,
            "SetDefaultDevice",
            side_effect=[None, OSError(), None, None],
        ) as change:
            with self.assertRaises(OSError):
                audio.apply(target, before)
            self.assertEqual(change.call_args_list[-1].args[0], "out")


def radio_rows(*rows):
    """Expose cached Win32 records without touching a radio."""
    data = iter(rows)

    def next_row(_, ptr):
        row = next(data, None)
        if row is None:
            return 0
        record = ptr._obj
        (
            record.address,
            record.name,
            record.cod,
            record.connected,
            record.authenticated,
        ) = row
        return 1

    radio = Mock()
    radio.BluetoothFindFirstDevice.side_effect = next_row
    radio.BluetoothFindNextDevice.side_effect = next_row
    return patch.object(winlink, "bt", radio)


def one_poll(choice="", *rows):
    monitor = Monitor()
    monitor.selected = choice
    monitor.check.wait = lambda _: monitor.stop.set()
    with (
        radio_rows(*rows),
        patch.object(winlink, "cached_level", return_value=76),
        patch("link.Session") as session,
        patch("link.threading.Thread"),
    ):
        monitor.poll()
        monitor.end_session()
    key, state = monitor.events.get_nowait()
    assert key == "status"
    return state, session


OPPO = winlink.Device(23, True, winlink.MODEL)
GENERIC = (17, "TWS i12", 0x240418, True, True)
ENCO = (23, winlink.MODEL, 0x240418, True, True)


class Universal(unittest.TestCase):
    def test_generic_record_keeps_windows_battery_without_control_socket(self):
        status, session = one_poll(
            "",
            GENERIC,
            (30, "Keys", 0x540, True, True),
            (41, "Nearby", 0x418, True, False),
        )
        self.assertTrue(status.connected)
        self.assertEqual(status.cache, 76)
        self.assertEqual(status.device.name, "TWS i12")
        session.assert_not_called()

    def test_explicit_generic_selection_beats_an_online_enco(self):
        status, session = one_poll("bt:17", ENCO, GENERIC)
        session.assert_not_called()
        self.assertEqual(status.device.address, 17)
        gone, control = one_poll("bt:17", ENCO)
        self.assertFalse(gone.connected)
        control.assert_not_called()

    def test_generic_does_not_enter_lab_lookup(self):
        with radio_rows(GENERIC):
            self.assertIsNone(winlink.paired())

    def test_selector_keeps_enco_on_auto_and_avoids_guessing_other_pairs(self):
        status, session = one_poll("", GENERIC, ENCO)
        self.assertTrue(status.enco)
        self.assertEqual(session.call_args.args[0], 23)
        waiting, session = one_poll("", GENERIC, (42, "Speaker", 0x414, True, True))
        self.assertIsNone(waiting.device)
        session.assert_not_called()

    def test_watch_runs_com_in_an_isolated_worker_and_releases_session(self):
        from threading import Thread

        monitor = Monitor()
        monitor.check.wait = lambda _: monitor.stop.set()
        with (
            radio_rows(GENERIC),
            patch.object(winlink, "cached_level", return_value=None),
        ):
            worker = Thread(target=monitor.watch, daemon=True)
            worker.start()
            worker.join(3)
            self.assertFalse(worker.is_alive())
            self.assertFalse(monitor.events.empty())
            self.assertEqual(monitor.events.get_nowait()[1].device.name, "TWS i12")
            self.assertIsNone(monitor.session)

    def test_manual_output_mode_matches_ids_even_if_named_enco(self):
        device = SimpleNamespace(id="LE-2", FriendlyName=winlink.MODEL)
        with (
            patch.object(audio.AudioUtilities, "GetDeviceEnumerator") as lookup,
            patch.object(audio.AudioUtilities, "CreateDevice", return_value=device),
            patch.object(audio.AudioUtilities, "GetEndpointDataFlow", return_value=0),
        ):
            lookup.return_value.GetDevice.return_value.GetState.return_value = 1
            status, session = one_poll("out:LE-2", ENCO, GENERIC)
            session.assert_not_called()
            self.assertTrue(status.connected)
            self.assertIsNone(status.cache)
            self.assertFalse(status.device.enco)
            self.assertTrue(status.device.matches("LE-2", winlink.MODEL))
            self.assertFalse(status.device.matches("LE-1", winlink.MODEL))

    def test_unknown_device_never_opens_an_oppo_socket(self):
        with (
            radio_rows(GENERIC),
            patch.object(winlink.socket, "socket") as sock,
            patch.object(winlink.ws, "connect", return_value=0),
        ):
            with self.assertRaises(OSError):
                winlink.connect_control(17)
            sock.assert_not_called()

    def test_duplicate_names_disable_automatic_endpoint_matching(self):
        status, _ = one_poll("bt:17", GENERIC, (19, *GENERIC[1:]))
        self.assertTrue(status.connected)
        self.assertFalse(status.device.matches("buds", "Headphones (TWS i12)"))

    def test_unknown_product_id_does_not_enable_commands(self):
        s = actual_session()
        s.channel = Mock()
        s.report.model = None
        s.requests.put(("noise", 4))
        s.step(time.monotonic())
        s.channel.sendall.assert_not_called()


class Interface(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.app = QApplication.instance() or QApplication([])
        theme(cls.app)

    def setUp(self):
        self.monitor = Monitor()
        self.monitor.request = Mock()
        self.window = Flyout(self.monitor, offline_test=True)
        self.window.show()
        self.app.processEvents()

    def tearDown(self):
        self.window.hide()
        self.window.deleteLater()
        self.app.processEvents()

    def capture(self, name, widget=None):
        self.app.processEvents()
        self.app.processEvents()
        QTest.qWait(65)
        if os.getenv("ENCO_TEST_IMAGES"):
            path = Path("build/screens")
            path.mkdir(exist_ok=True, parents=True)
            self.assertTrue(
                (widget or self.window).grab().save(str(path / (name + ".png")))
            )

    def test_reconnected_slot_list_displays_cinema_and_detail(self):
        # The list from the fresh connection after the live save and restoration.
        after = bytes.fromhex(
            "000300fa0607054d79204551063e00fafa00fae803faa00ffa401ffa803efa00fa06080643696e656d61063e0003fa0001e803ffa00f02401f01803e0201fa0609054d79204551063e00fffa0000e80300a00f02401f03803e02"
        )
        w = self.window
        w.update_status(Status(OPPO))
        w.info = actual_session().report
        w.info.apply(0x8106, bytes.fromhex("00 02 01 1e 02 1e"))
        w.info.apply(0x810F, bytes.fromhex("00 09"))
        w.info.apply(0x8122, after)
        w.render()
        self.assertEqual("Detail · #9", w.presets.placeholderText())
        self.assertEqual([7, 8, 9], [c.id for c in w.info.custom])
        flat, cinema, detail = w.info.custom
        self.assertEqual(flat.levels, (-6,) * 6)
        self.assertEqual(cinema.name, "Cinema")
        self.assertEqual(cinema.levels, SHAPES["Cinema"])
        self.assertEqual(detail.levels, SHAPES["Detail"])
        self.assertEqual([9], [c.id for c in w.info.custom if c.selected])
        self.capture("buds13")
        w.edit_preset()
        d = w.editor
        d.options.setCurrentIndex(d.options.findData(8))
        d.options.activated.emit(d.options.currentIndex())
        self.assertTrue(d.activate.isEnabled())
        self.assertFalse(d.save.isEnabled())
        self.capture("eq-saved13", d)
        self.monitor.request.assert_not_called()
        d.reject()

    def test_same_name_earbud_slots_in_editor(self):
        w = self.window
        w.update_status(Status(OPPO))
        w.info = actual_session().report
        w.info.apply(0x810F, b"\x00\x09")
        w.info.apply(0x8122, THREE_SLOTS)
        w.render()
        self.assertEqual("Detail · #9", w.presets.placeholderText())
        w.edit_preset()
        d = w.editor
        self.assertFalse(d.save.isEnabled())
        for idx in (7, 8, 9):
            desc = d.options.itemText(d.options.findData(idx))
            self.assertIn(f"#{idx}", desc)
            self.assertEqual("Active" in desc, idx == 9)
        d.options.setCurrentIndex(d.options.findData(8))
        d.options.activated.emit(d.options.currentIndex())
        self.assertTrue(d.activate.isEnabled())
        self.assertEqual(d.result_preset().levels, SHAPES["Bass"])
        self.assertIn("My EQ · Bass", d.options.currentText())
        self.capture("eq-slots", d)
        d.shapes["Cinema"].click()
        self.assertEqual("Cinema", d.name.text())
        self.assertTrue(d.save.isEnabled())
        d.name.setText("my eq")
        self.assertFalse(d.save.isEnabled())
        self.monitor.request.assert_not_called()
        d.reject()

    def test_live_profile_controls(self):
        win = self.window
        win.update_status(Status(OPPO))
        win.info = actual_session().report
        win.render()
        self.app.processEvents()
        self.assertTrue(win.sound.isVisible())
        self.assertEqual(win.noise[1].property("tone"), "active")
        self.assertEqual(win.presets.currentData(), 0)
        self.assertEqual(win.hold.currentData(), 3)
        self.assertEqual(len(win.touch_fields), 8)
        self.assertTrue(win.custom.isVisible())
        self.monitor.request.assert_not_called()

    def test_switch_to_unknown_earbuds_clears_enco_hardware_and_timer(self):
        win = self.window
        win.update_status(Status(OPPO))
        win.info = model()
        win.render()
        with (
            patch.object(audio, "default_output", return_value="buds"),
            patch.object(win, "pref", return_value=True),
            patch.object(audio, "output_volume", return_value=25),
            patch("app.threading.Thread") as thread,
        ):
            win.sleep_toggle.click()
            win.using_buds = True
            status, _ = one_poll("", GENERIC)
            win.update_status(status)
            self.assertFalse(win.sleep_timer.isActive())
            thread.assert_not_called()
        self.assertIn("TWS i12", win.hero.accessibleName())
        self.assertIn("TWS i12", win.popup.hero.accessibleName())
        self.assertFalse(win.sound.isVisible())
        self.assertFalse(win.touch_card.isVisible())
        self.assertFalse(win.found.isVisible())
        win.cycle()
        self.monitor.request.assert_not_called()
        win.toast.hide()
        self.capture("universal14")
        win.setFixedSize(350, 540)
        self.capture("universal-compact14")
        self.assertEqual(win.stack.widget(0).horizontalScrollBar().maximum(), 0)

    def test_device_menu_allows_picking_a_second_brand_or_exact_endpoint(self):
        win = self.window
        with (
            TemporaryDirectory() as folder,
            radio_rows(ENCO, GENERIC),
            patch.object(
                audio,
                "routes",
                return_value=[
                    audio.Port("Headphones (Wireless LE)", "le-id", False),
                    audio.Port("Internal microphone", "laptop", True),
                ],
            ),
        ):
            win.prefs = QSettings(str(Path(folder) / "pick.ini"), QSettings.IniFormat)
            menu = win.device_menu()
            menu.resize(menu.sizeHint())
            self.capture("devices14", menu)
            choices = {a.data(): a for a in menu.actions() if a.data()}
            self.assertEqual(set(choices), {"bt:17", "bt:23", "out:le-id"})
            choices["bt:17"].trigger()
            self.assertEqual(self.monitor.selected, "bt:17")
            self.assertEqual(win.prefs.value("device"), "bt:17")
            choices["out:le-id"].trigger()
            self.assertEqual(self.monitor.selected, "out:le-id")
            win.prefs.sync()
        self.monitor.request.assert_not_called()

    def test_picker_names_cannot_insert_menu_shortcuts_or_overflow(self):
        weird = (12, "A&B\tCtrl+X\n" + "E" * 202, 0x418, True, True)
        with (
            radio_rows(weird),
            patch.object(
                audio,
                "routes",
                return_value=[
                    audio.Port("Headset", "first", False),
                    audio.Port("Headset", "second", False),
                ],
            ),
        ):
            menu = self.window.device_menu()
            choices = {a.data(): a.text() for a in menu.actions() if a.data()}
            text = choices["bt:12"]
            self.assertIn("A&&B", text)
            self.assertNotIn("\n", text)
            self.assertNotIn("\t", text)
            self.assertLess(menu.sizeHint().width(), 430)
            self.assertNotEqual(choices["out:first"], choices["out:second"])

    def test_route_watcher_refreshes_a_returning_speaker_and_ignores_late_results(self):
        w = self.window
        speaker = winlink.Device(17, True, "Pocket Speaker")
        phone = audio.Port("Headset (Pocket Speaker Hands-Free)", "hfp", False)
        stereo = audio.Port("Speakers (Pocket Speaker)", "music", False)
        with (
            patch.object(audio, "routes", return_value=[phone]) as routes,
            patch.object(audio, "defaults", return_value={}),
            patch.object(audio, "output_volume", return_value=None),
        ):
            w.update_status(Status(speaker))
            w.tab(1)
            self.assertIn("Pocket Speaker", w.current_route.text())
            self.assertFalse(w.music.isEnabled())
            routes.return_value = [phone, stereo]
            self.monitor.poll_audio()
            self.monitor.poll_audio()
            self.assertEqual(self.monitor.events.qsize(), 1)
            with patch.object(
                audio, "routes", side_effect=AssertionError("UI enumerated audio")
            ):
                w.pump()
                self.assertTrue(w.music.isEnabled())
                self.assertNotIn("hands-free", w.current_route.text())
            routes.return_value = [phone]
            self.monitor.poll_audio()
            routes.return_value = [stereo]
            w.update_audio()
            w.pump()
            self.assertTrue(w.music.isEnabled())
            # A Bluetooth record can stay connected as both Windows audio
            # endpoints disappear, then come back without a new pairing.
            routes.return_value = []
            self.monitor.poll_audio()
            w.pump()
            self.assertFalse(w.music.isEnabled() or w.calls.isEnabled())
            self.assertFalse(w.sleep_toggle.isEnabled())
            self.assertIn("no playback output", w.current_route.text())
            routes.return_value = [stereo]
            self.monitor.poll_audio()
            w.pump()
            self.assertTrue(w.music.isEnabled() and w.sleep_toggle.isEnabled())
            w.tab(0)
            routes.reset_mock()
            self.monitor.poll_audio()
            routes.assert_not_called()

    def test_speaker_can_play_without_mic_and_keeps_input_roles_untouched(self):
        w = self.window
        speaker = winlink.Device(17, True, "Pocket Speaker")
        ports = [audio.Port("Speakers (Pocket Speaker)", "bt", False)]
        before = {(0, role): "old" for role in audio.ROLES}
        with (
            patch.object(audio, "routes", return_value=ports),
            patch.object(audio, "defaults", return_value=before),
            patch.object(audio, "output_volume", return_value=None),
            patch.object(audio, "apply", return_value={}) as change,
        ):
            w.update_status(Status(speaker))
            w.tab(1)
            self.assertTrue(w.music.isEnabled())
            self.assertFalse(w.calls.isEnabled())
            self.assertIsNone(w.mic.currentData())
            self.assertIn("playback only", w.music.text().lower())
            w.music.click()
            self.assertEqual(
                change.call_args.args[0], {(0, r): "bt" for r in audio.ROLES}
            )
            ports.append(audio.Port("New microphone", "new", True))
            before.update({(1, r): "new" for r in audio.ROLES})
            w.update_audio()
            self.assertIsNone(w.mic.currentData())
            w.music.click()
            self.assertEqual(
                change.call_args.args[0], {(0, r): "bt" for r in audio.ROLES}
            )

    def test_music_uses_the_windows_media_mic_before_an_unrelated_headset(self):
        w = self.window
        ports = [
            audio.Port("Headset (Other headphones)", "other", True),
            audio.Port("Microphone array", "pc", True),
            audio.Port("Headphones (TWS i12)", "stereo", False),
        ]
        with (
            patch.object(audio, "routes", return_value=ports),
            patch.object(
                audio, "defaults", return_value={(1, audio.ERole.eMultimedia): "pc"}
            ),
            patch.object(audio, "output_volume", return_value=None),
        ):
            w.update_status(Status(winlink.Device(17, True, "TWS i12")))
            w.tab(1)
            self.assertEqual(w.mic.currentData(), "pc")
            w.mic.setCurrentIndex(w.mic.findData("other"))
            w.update_audio()
            self.assertEqual(w.mic.currentData(), "other")
            w.mic.setCurrentIndex(w.mic.findText("Keep current microphones"))
            w.update_audio()
            self.assertIsNone(w.mic.currentData())
            self.assertIn("playback only", w.music.text().lower())

    def test_hands_free_only_keeps_calls_and_recovers_when_stereo_appears(self):
        w = self.window
        ports = [
            audio.Port("Headset Earphone (TWS i12 Hands-Free)", "hfp", False),
            audio.Port("Headset Microphone (TWS i12)", "callMic", True),
            audio.Port("PC mic", "pc", True),
        ]
        with (
            patch.object(audio, "routes", return_value=ports),
            patch.object(audio, "defaults", return_value={}),
            patch.object(audio, "output_volume", return_value=None),
        ):
            device = winlink.Device(17, True, "TWS i12")
            w.update_status(Status(device))
            w.tab(1)
            self.assertFalse(w.music.isEnabled())
            self.assertTrue(w.calls.isEnabled())
            self.assertIn("hands-free", w.current_route.text())
            ports.append(audio.Port("Speakers (TWS i12)", "stereo", False))
            w.update_audio()
            self.assertTrue(w.music.isEnabled() and w.calls.isEnabled())
            self.assertEqual(audio.profile_output(ports, device, False).id, "stereo")
            self.assertEqual(audio.profile_output(ports, device, True).id, "hfp")

    def test_unknown_brand_audio_and_timer_use_only_its_own_output(self):
        w = self.window
        status, _ = one_poll("", GENERIC)
        ports = [
            audio.Port("Microphone", "laptop", True),
            audio.Port("Headphones (TWS i12)", "buds", False),
            audio.Port("Headset (TWS i12 Hands-Free AG Audio)", "budsMic", True),
            audio.Port("Headphones (TWS i12 Pro)", "different", False),
        ]
        speaker = Mock(id="buds", FriendlyName=ports[1].name)
        speaker.EndpointVolume.GetMasterVolumeLevelScalar.return_value = 0.32
        before = {
            (direction, role): "buds" if not direction else "laptop"
            for direction in (0, 1)
            for role in audio.ROLES
        }
        with (
            patch.object(audio, "routes", return_value=ports),
            patch.object(audio, "defaults", return_value=before),
            patch.object(audio.AudioUtilities, "GetSpeakers", return_value=speaker),
            patch.object(audio, "apply", return_value={}) as change,
        ):
            w.update_status(status)
            w.tab(1)
            self.assertTrue(w.volume.isEnabled())
            self.assertEqual(w.volume.value(), 32)
            self.assertTrue(w.music.isEnabled() and w.calls.isEnabled())
            self.assertEqual(w.mic.currentData(), "laptop")
            self.capture("audio14")
            w.music.click()
            self.assertEqual(set(change.call_args.args[0].values()), {"buds", "laptop"})
            w.sleep_toggle.click()
            self.assertTrue(w.sleep_timer.isActive())
            w.calls.click()
            self.assertEqual(
                set(change.call_args.args[0].values()), {"buds", "budsMic"}
            )
            w.volume.setValue(48)
            level = speaker.EndpointVolume.SetMasterVolumeLevelScalar
            level.assert_called_once_with(0.48, None)
            speaker.FriendlyName = ports[-1].name
            speaker.id = "different"
            w.volume.setValue(40)
            self.assertEqual(level.call_count, 1)
            w.volume_read()
            self.assertFalse(w.volume.isEnabled())

    def test_generic_eq_exports_only_bands_and_reserves_boost_headroom(self):
        w = self.window
        w.update_status(one_poll("", GENERIC)[0])
        w.edit_preset()
        d = w.editor
        d.shapes["Bass"].click()
        d.name.setText("Draft name")
        self.assertFalse(d.save.isVisible())
        self.assertIn("playback", d.status.text())
        self.capture("eq-generic14", d)
        with patch.object(QApplication, "clipboard") as clipboard:
            d.copy_apo.click()
            clipboard.return_value.setText.assert_called_once_with(
                "Preamp: -4 dB\nGraphicEQ: 62 4; 250 2; 1000 0; 4000 -1; 8000 0; 16000 1"
            )
            d.set_levels((-6,) * 6)
            d.copy_apo.click()
            self.assertTrue(
                clipboard.return_value.setText.call_args.args[0].startswith(
                    "Preamp: 0 dB\n"
                )
            )
        self.monitor.request.assert_not_called()
        d.reject()

    def test_switch_from_enco_drops_delayed_reports_and_routes(self):
        w = self.window
        old = self.monitor.make_session(23)
        self.monitor.session = old
        w.update_status(Status(OPPO))
        w.info = model()
        w.render()
        w.update_status(one_poll("", GENERIC)[0])
        old.publish(model(), True, True)
        w.pump()
        self.assertFalse(w.busy)
        self.assertFalse(w.found.isVisible())
        self.assertFalse(w.sound.isVisible())
        self.monitor.request.assert_not_called()

    def test_manual_output_mode_hides_bluetooth_claims(self):
        win = self.window
        win.update_status(Status(winlink.Device(0, True, "Headphones (LE)", "output")))
        self.assertFalse(win.found.isVisible())
        self.assertEqual(win.hero.caption, "Windows output available")
        self.assertFalse(win.calls.isVisible())
        with (
            patch.object(
                audio,
                "routes",
                return_value=[
                    audio.Port("Headphones (LE)", "output", False),
                    audio.Port("Other mic", "mic", True),
                ],
            ),
            patch.object(audio, "defaults", return_value={}),
            patch.object(audio, "output_volume", return_value=27),
        ):
            win.tab(1)
            self.assertFalse(win.calls.isVisible())
            self.assertTrue(win.music.isEnabled())

    def test_interaction(self):
        win = self.window
        win.update_status(Status(replace(OPPO, connected=False), 90))
        self.capture("paired")
        self.assertFalse(win.sound.isVisible())
        win.update_status(Status(OPPO, 90))
        self.capture("waiting")
        win.info = model()
        win.render()
        self.capture("synthetic")
        self.assertTrue(win.sound.isVisible())
        win.noise[4].setFocus()
        QTest.keyClick(win.noise[4], Qt.Key_Space)
        self.monitor.request.assert_called_once_with("noise", 4)
        self.assertEqual(win.info.noise, 1)
        self.assertEqual(win.noise[1].property("tone"), "active")
        win.popup.show()
        self.capture("synthetic-popup", win.popup)
        win.popup.hide()
        win.stack.widget(0).ensureWidgetVisible(win.assignments)
        self.capture("synthetic-touch")
        with (
            patch.object(audio, "routes", return_value=[]),
            patch.object(audio, "defaults", return_value={}),
            patch.object(audio, "output_volume", return_value=None),
        ):
            QTest.mouseClick(win.tabs[1], Qt.LeftButton)
            self.assertEqual(win.stack.currentIndex(), 1)
            self.capture("audio")
        win.tab(2)
        self.capture("setup")
        win.tab(0)
        win.update_status(Status(replace(OPPO, connected=False)))
        self.assertFalse(win.sound.isVisible())
        QTest.keyClick(win, Qt.Key_Escape)
        self.assertFalse(win.isVisible())

    def test_disconnect_and_auto_pause(self):
        win = self.window
        with (
            patch.object(win, "pref", return_value=True),
            patch.object(audio, "output_volume", return_value=37),
            patch("app.threading.Thread") as thread,
        ):
            win.update_status(Status(OPPO))
            win.update_status(Status(replace(OPPO, connected=False)))
            win.update_status(Status(replace(OPPO, connected=False)))
            thread.assert_called_once_with(target=win.pause_media, daemon=True)
            thread.return_value.start.assert_called_once()

    def test_touch_choice_waits_for_buds(self):
        win = self.window
        win.update_status(Status(OPPO))
        win.info = model()
        win.render()
        row = win.info.touch[1]
        field = win.touch_fields[row]
        field.setCurrentIndex(field.findData(17))
        field.activated.emit(field.currentIndex())
        self.monitor.request.assert_called_once_with("touch", (row, 17))
        self.assertEqual(field.currentData(), row[3])

    def test_shortcuts_report_collisions_and_filter_messages(self):
        callback = Mock()
        keys = Shortcuts(callback)
        with (
            patch("app.user.RegisterHotKey", side_effect=[1, 0, 1]),
            patch("app.user.UnregisterHotKey") as release,
        ):
            self.assertEqual(keys.enable(True), ["N"])
            message = w.MSG()
            message.message, message.wParam = 0x312, 12
            self.assertEqual(
                keys.nativeEventFilter(
                    b"windows_dispatcher_MSG", ctypes.addressof(message)
                ),
                (True, 0),
            )
            callback.assert_called_once_with(12)
            keys.enable(False)
            self.assertEqual(release.call_count, 2)
            self.assertEqual(
                keys.nativeEventFilter(
                    b"windows_dispatcher_MSG", ctypes.addressof(message)
                ),
                (False, 0),
            )

    def test_timer_start_extend_cancel_and_disconnect(self):
        w = self.window
        with (
            patch.object(
                audio,
                "routes",
                return_value=[
                    audio.Port("OPPO Enco Buds3 Pro+", "buds", False),
                    audio.Port("Studio mic", "mic", True),
                ],
            ),
            patch.object(
                audio,
                "defaults",
                return_value={
                    (0, audio.ERole.eMultimedia): "buds",
                    (1, audio.ERole.eCommunications): "mic",
                },
            ),
            patch.object(audio, "output_volume", return_value=31),
            patch.object(audio, "default_output", return_value="buds") as endpoint,
            patch("app.threading.Thread") as thread,
        ):
            w.tab(1)
            self.assertFalse(w.sleep_toggle.isEnabled())
            w.update_status(Status(OPPO))
            w.sleep_toggle.click()
            self.assertTrue(w.sleep_timer.isActive())
            initial = w.sleep_end
            w.sleep_more.click()
            self.assertEqual(w.sleep_end - initial, 600)
            self.capture("timer")
            w.sleep_toggle.click()
            self.assertFalse(w.sleep_timer.isActive())
            endpoint.return_value = None
            w.sleep_toggle.click()
            self.assertFalse(w.sleep_timer.isActive())
            endpoint.return_value = "buds"
            w.sleep_toggle.click()
            w.update_status(Status(replace(OPPO, connected=False)))
            self.assertFalse(w.sleep_timer.isActive())
            thread.assert_not_called()

    def test_sleep_skips_late_or_disconnected_expiry(self):
        w = self.window
        with (
            patch.object(audio, "default_output", return_value="buds"),
            patch("app.threading.Thread") as thread,
        ):
            w.update_status(Status(OPPO))
            w.sleep_toggle.click()
            w.sleep_end = time.monotonic() - 70
            w.sleep_expired()
            thread.assert_not_called()
            w.sleep_toggle.click()
            w.sleep_end = time.monotonic()
            w.sleep_expired()
            thread.return_value.start.assert_called_once()

    def test_eq_library_validates_and_recalls_offline_draft(self):
        with TemporaryDirectory() as d:
            win = self.window
            win.prefs = QSettings(str(Path(d) / "test.ini"), QSettings.IniFormat)
            win.edit_preset()
            dialog = win.editor
            dialog.shapes["Cinema"].click()
            self.assertEqual(dialog.result_preset().levels, SHAPES["Cinema"])
            dialog.name.setText("音" * 7)
            self.assertFalse(dialog.local.isEnabled())
            dialog.name.setText("Evening")
            dialog.local.click()
            saved = load_library(win.prefs.value(LIBRARY_KEY))
            self.assertEqual(saved["Evening"][1], SHAPES["Cinema"])
            dialog.reset.click()
            dialog.apply_local("Evening")
            self.assertEqual(dialog.result_preset().levels, SHAPES["Cinema"])
            self.assertFalse(dialog.save.isEnabled())
            self.capture("eq-library", dialog)
            dialog.remove_local("Evening")
            self.assertEqual(dialog.library, {})
            self.assertTrue(dialog.library_button.isEnabled())
            dialog.restore_local()
            self.assertEqual(dialog.library, saved)
            self.monitor.request.assert_not_called()
            dialog.reject()
            win.prefs.clear()
            win.prefs.sync()

    def test_graphite_theme_and_selected_contrast(self):
        win = self.window
        self.assertIs(win.hero.art, win.popup.hero.art)
        art = win.hero.art.toImage()
        self.assertTrue(art.hasAlphaChannel())
        self.assertFalse(art.isNull())
        self.assertTrue(art.allGray())
        self.assertEqual(art.pixelColor(0, 0).alpha(), 0)
        win.update_status(Status(OPPO))
        win.info = actual_session().report
        win.render()
        win.hero.setFocusPolicy(Qt.StrongFocus)
        win.hero.setFocus()
        self.capture("buds12")
        viewport = win.stack.widget(0).viewport()
        for widget in (win.custom, win.found):
            self.assertLessEqual(
                widget.mapTo(viewport, widget.rect().bottomLeft()).y(),
                viewport.height(),
            )
        win.edit_preset()
        d = win.editor
        QTest.mouseClick(d.shapes["Cinema"], Qt.LeftButton)
        d.shapes["Cinema"].setFocus()
        self.capture("eq-cinema", d)
        image = d.grab().toImage()
        self.assertLess(image.pixelColor(4, 4).lightness(), 32)
        for y in range(6, image.height(), 13):
            for x in range(6, image.width(), 11):
                r, g, b, _ = image.pixelColor(x, y).getRgb()
                self.assertLessEqual(max(r, g, b) - min(r, g, b), 12)
        chosen = d.shapes["Cinema"].grab().toImage()
        self.assertGreater(chosen.pixelColor(10, chosen.height() // 2).lightness(), 226)
        d.fine.click()
        d.fine.setFocus()
        d.resize(476, 805)
        self.capture("eq-fine", d)
        QTest.keyClick(d, Qt.Key_Escape)
        self.assertFalse(d.isVisible())
        self.monitor.request.assert_not_called()

    def test_eq_key_mouse_and_undo(self):
        d = PresetDialog(self.window, ())
        d.show()
        self.app.processEvents()
        d.shapes["Bass"].click()
        c = d.chart
        c.setFocus()
        QTest.keyClick(c, Qt.Key_Right)
        QTest.keyClick(c, Qt.Key_Up)
        self.assertEqual(d.result_preset().levels[3], 0)
        d.undo.click()
        self.assertEqual(d.result_preset().levels, SHAPES["Bass"])
        start = QPoint(round(c.x(0)), round(c.y(4)))
        end = QPoint(round(c.x(0)), round(c.y(1)))
        QTest.mousePress(c, Qt.LeftButton, pos=start)
        QTest.mouseMove(c, end)
        QTest.mouseRelease(c, Qt.LeftButton, pos=end)
        self.assertEqual(d.result_preset().levels[0], 1)
        d.undo.click()
        self.assertEqual(d.result_preset().levels[0], 4)
        d.easy.click()
        d.simple[0][1].setValue(2)
        self.assertEqual(d.result_preset().levels[:2], (3, 1))
        d.reset.click()
        self.assertEqual(d.result_preset().levels, SHAPES["Balanced"])
        d.reject()

    def test_easy_eq_matches_android_grouping_rounding_and_limits(self):
        d = PresetDialog(self.window, ())
        bass, voices, treble = (row[1] for row in d.simple)
        d.shapes["Cinema"].click()
        self.assertEqual([row[1].value() for row in d.simple], [2, -1, 2])
        self.assertEqual(
            [row[2].text() for row in d.simple], ["+2 dB", "-1 dB", "+2 dB"]
        )
        treble.setValue(3)
        self.assertEqual(d.result_preset().levels, (3, 1, -1, 3, 2, 3))
        treble.setValue(treble.maximum())
        self.assertEqual(d.result_preset().levels[3:], (6, 6, 6))
        bass.setValue(bass.minimum())
        self.assertEqual(d.result_preset().levels[:2], (-6, -6))
        d.load(
            Custom(bands=(62, 300, 301, 3999, 4000, 8000), levels=(4, 1, -2, -1, 0, 1))
        )
        bass, voices, treble = (row[1] for row in d.simple)
        self.assertEqual([bass.value(), voices.value(), treble.value()], [3, -1, 1])
        voices.setValue(0)
        self.assertEqual(d.result_preset().levels, (4, 1, -1, 0, 0, 1))
        d.reject()

    def test_easy_slider_drag_back_to_origin_keeps_tonal_shape(self):
        d = PresetDialog(self.window, ())
        d.shapes["Cinema"].click()
        bass = d.simple[0][1]
        bass.setSliderDown(True)
        bass.setValue(6)
        bass.setValue(2)
        bass.setSliderDown(False)
        self.assertEqual(d.result_preset().levels, SHAPES["Cinema"])
        d.reject()

    def test_clipped_easy_gain_follows_slider(self):
        d = PresetDialog(self.window, ())
        d.load(Custom(levels=(-6, 6, 0, 0, 0, 0)))
        bass = d.simple[0][1]
        bass.setValue(4)
        self.assertEqual(bass.value(), 4)
        self.assertEqual(d.result_preset().levels[:2], (2, 6))

    def test_pro_plus_slot_labels_and_unchanged_same_name_activation(self):
        w = self.window
        w.update_status(Status(OPPO))
        w.info = actual_session().report
        w.info.apply(0x810F, bytes([0, 9]))
        w.info.apply(0x8122, THREE_SLOTS)
        w.render()
        w.edit_preset()
        d = w.editor
        for i in (7, 8, 9):
            self.assertIn(f"#{i}", d.options.itemText(d.options.findData(i)))
        self.assertIn("Active", d.options.itemText(d.options.findData(9)))
        d.select(8)
        self.assertTrue(d.activate.isEnabled())
        d.shapes["Cinema"].click()
        self.assertTrue(d.save.isEnabled())
        d.select(9)
        self.assertFalse(d.activate.isEnabled())
        w.info.eq = 7
        d.sync()
        self.assertNotIn("Active", d.options.itemText(d.options.findData(7)))
        w.info.custom = tuple(replace(p, selected=p.id == 7) for p in w.info.custom)
        d.sync()
        self.assertIn("Active", d.options.itemText(d.options.findData(7)))
        self.assertTrue(d.activate.isEnabled())
        d.select(7)
        self.assertFalse(d.activate.isEnabled())
        self.monitor.request.assert_not_called()

    def test_draft_comparison_is_independent_and_local(self):
        w = self.window
        w.update_status(Status(OPPO))
        w.info = actual_session().report
        w.edit_preset()
        d = w.editor
        d.shapes["Bass"].click()
        d.name.setText("First")
        d.draft_buttons[1].click()
        self.assertEqual(d.result_preset().levels, SHAPES["Bass"])
        d.shapes["Warm"].click()
        d.name.setText("Other")
        self.capture("eq-compare", d)
        d.draft_buttons[0].click()
        self.assertEqual(d.result_preset().name, "First")
        self.assertEqual(d.result_preset().levels, SHAPES["Bass"])
        d.draft_buttons[1].click()
        self.assertEqual(d.result_preset().name, "Other")
        self.assertEqual(d.result_preset().levels, SHAPES["Warm"])
        d.undo.click()
        self.assertEqual(d.result_preset().levels, SHAPES["Bass"])
        self.monitor.request.assert_not_called()
        d.reject()

    def test_existing_profile_has_explicit_activation_and_stale_draft_protection(self):
        w = self.window
        w.update_status(Status(OPPO))
        w.info = actual_session().report
        p = Custom(id=4, name="First")
        w.info.custom = (p,)
        w.edit_preset()
        d = w.editor
        d.select(4)
        self.assertTrue(d.activate.isEnabled())
        d.draft_buttons[1].click()
        w.info.custom = (replace(p, name="Different"),)
        w.render()
        d.draft_buttons[0].click()
        self.assertEqual(d.result_preset().id, 0)
        self.monitor.request.assert_not_called()
        d.select(4)
        d.activate.click()
        updated = w.info.custom[0]
        self.monitor.request.assert_called_once_with(
            "custom", EditPreset(updated, updated)
        )
        d.reject()

    def test_failed_save_cannot_retarget_an_external_replacement(self):
        from PySide6.QtWidgets import QMessageBox

        win = self.window
        win.update_status(Status(OPPO))
        win.info = actual_session().report
        p = Custom(id=4, name="First")
        win.info.custom = (p,)
        win.edit_preset()
        d = win.editor
        d.select(4)
        d.shapes["Bass"].click()
        with patch(
            "PySide6.QtWidgets.QMessageBox.question", return_value=QMessageBox.Yes
        ):
            d.save.click()
        win.busy = True
        win.render()
        win.info.custom = (replace(p, name="Another device"),)
        win.render()
        win.busy = False
        win.render()
        self.assertEqual(d.result_preset().id, 0)
        self.assertEqual(d.result_preset().levels, SHAPES["Bass"])
        self.assertIn("unconfirmed", d.status.text())
        d.reject()

    def test_eq_busy_retry_and_confirm(self):
        win = self.window
        win.update_status(Status(OPPO))
        win.info = actual_session().report
        win.edit_preset()
        d = win.editor
        d.shapes["Cinema"].click()
        self.capture("eq-writing", d)
        p = d.result_preset()
        d.save.click()
        self.assertFalse(d.save.isEnabled())
        d.save.click()
        self.monitor.request.assert_called_once_with("custom", p)
        win.busy = True
        win.render()
        win.busy = False
        win.render()
        self.assertIn("unconfirmed", d.status.text())
        self.assertEqual(d.result_preset(), p)
        d.save.click()
        win.busy = True
        win.render()
        win.info.custom = (replace(p, id=4, selected=True),)
        win.info.eq = 4
        win.info.confirmed_custom = p
        win.busy = False
        win.render()
        self.assertIn("and confirmed", d.status.text())
        self.assertEqual(d.result_preset().id, 4)
        self.assertFalse(d.save.isEnabled())
        d.reject()

    def test_eq_handles_full_memory_and_concurrent_edits(self):
        win = self.window
        win.update_status(Status(OPPO))
        win.info = actual_session().report
        win.info.custom = tuple(Custom(id=i, name=f"Profile {i}") for i in (3, 4, 5))
        win.edit_preset()
        d = win.editor
        self.assertFalse(d.save.isEnabled())
        d.options.setCurrentIndex(2)
        d.options.activated.emit(2)
        d.shapes["Detail"].click()
        self.assertTrue(d.save.isEnabled())
        d.resize(352, 510)
        d.fine.click()
        self.capture("eq-compact", d)
        self.assertEqual(d.scroll.horizontalScrollBar().maximum(), 0)
        self.assertGreater(d.scroll.verticalScrollBar().maximum(), 0)
        self.assertEqual(d.result_preset().id, 4)
        win.info.custom = (Custom(3), Custom(4, name="External"), Custom(5))
        win.render()
        self.assertEqual(d.result_preset().id, 0)
        self.assertFalse(d.save.isEnabled())
        win.update_status(Status(replace(OPPO, connected=False)))
        self.assertEqual(d.result_preset().levels, SHAPES["Detail"])
        self.assertFalse(d.save.isEnabled())
        self.monitor.request.assert_not_called()
        d.reject()

    def test_preset_editor(self):
        dialog = PresetDialog(self.window, ())
        dialog.show()
        dialog.controls[1].setValue(3)
        self.capture("eq", dialog)
        self.assertEqual(dialog.result_preset().levels[1], 3)
        dialog.reject()

    def test_small_window(self):
        win = self.window
        win.setFixedSize(350, 540)
        win.update_status(Status(OPPO))
        win.info = model()
        win.render()
        self.capture("compact")
        self.assertGreater(win.sound.y(), win.hero.height())
        self.assertGreater(win.noise_panel.height(), win.noise[1].height())
        self.assertGreater(win.stack.widget(0).verticalScrollBar().maximum(), 0)
        self.assertEqual(win.stack.widget(0).horizontalScrollBar().maximum(), 0)
