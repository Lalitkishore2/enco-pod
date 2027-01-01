"""Offline Windows route checks. All endpoints, defaults and pairings are synthetic."""

import unittest
from types import SimpleNamespace
from unittest.mock import Mock, patch

import audio
import winlink
from link import Session
from protocol import MODEL_ID


def roles(output, mic=None):
    values = {(0, role): output for role in audio.ROLES}
    if mic:
        values.update({(1, role): mic for role in audio.ROLES})
    return values


class BluetoothMatrix(unittest.TestCase):
    def setUp(self):
        # Exercise the production enumeration, writes, readback and restore logic.
        self.api = self.enterContext(patch.object(audio, "AudioUtilities"))
        self.endpoints = {}
        self.current = roles("pc")
        self.endpoint("pc", "Speakers (Realtek Audio)")
        self.api.GetAllDevices.side_effect = lambda device_state: [
            d for d in self.endpoints.values() if d.GetState() == device_state
        ]
        self.api.GetEndpointDataFlow.side_effect = lambda key, _: (
            self.endpoints[key].flow
        )
        self.api.CreateDevice.side_effect = lambda device: device
        self.api.SetDefaultDevice.side_effect = self.set_default
        enum = self.api.GetDeviceEnumerator.return_value
        enum.GetDevice.side_effect = self.endpoints.get
        enum.GetDefaultAudioEndpoint.side_effect = self.get_default

    def endpoint(self, key, name, *, capture=False, state=1):
        device = SimpleNamespace(
            id=key,
            FriendlyName=name,
            flow=int(capture),
            GetState=Mock(return_value=state),
            GetId=Mock(return_value=key),
            EndpointVolume=Mock(),
        )
        self.endpoints[key] = device
        return device

    def get_default(self, flow, role):
        key = self.current.get((flow, audio.ERole(role)))
        if key is None:
            raise OSError("No default device")
        return self.endpoints[key]

    def set_default(self, key, roles):
        for role in roles:
            self.current[self.endpoints[key].flow, role] = key

    def test_music_routes_a_speaker_without_any_capture_devices(self):
        speaker = winlink.Device(1, True, "JBL GO 3")
        self.endpoint("bt", "Speakers (JBL GO 3 Stereo)")
        previous = audio.use_route(None, False, speaker)
        self.assertEqual(self.current, roles("bt"))
        self.assertEqual(previous, roles("pc"))
        audio.restore(previous)
        self.assertEqual(self.current, roles("pc"))

    def test_music_preserves_different_capture_defaults_if_mic_is_omitted(self):
        speaker = winlink.Device(1, True, "Soundcore Motion+")
        self.endpoint("bt", "Speakers (soundcore Motion+)")
        self.endpoint("camera", "Microphone (USB Webcam)", capture=True)
        self.endpoint("desk", "Microphone Array (Realtek Audio)", capture=True)
        self.current = roles("pc", "desk")
        self.current[1, audio.ERole.eCommunications] = "camera"
        before = self.current.copy()
        previous = audio.use_route(None, False, speaker)
        self.assertEqual(previous, roles("pc"))
        self.assertEqual(self.current, before | roles("bt"))
        self.assertEqual(self.api.SetDefaultDevice.call_count, 3)
        self.assertEqual(audio.use_route(None, False, speaker), {})
        self.assertEqual(self.api.SetDefaultDevice.call_count, 3)
        audio.restore(previous)
        self.assertEqual(self.current, before)

    def test_music_and_calls_with_unified_and_split_earbud_outputs(self):
        for label, split in (
            ("Galaxy Buds2 Pro", False),
            ("WH-1000XM4", True),
            ("TWS i12", True),
            (winlink.MODEL, False),
        ):
            with self.subTest(device=label, split=split):
                self.endpoints.pop("call", None)
                target = winlink.Device(1, True, label)
                self.endpoint("desk", "Microphone Array (Realtek Audio)", capture=True)
                self.endpoint(
                    "music", f"Headphones ({label}{' Stereo' if split else ''})"
                )
                self.endpoint(
                    "mic", f"Headset ({label} Hands-Free AG Audio)", capture=True
                )
                if split:
                    self.endpoint(
                        "call", f"Headset Earphone ({label} Hands-Free AG Audio)"
                    )
                self.current = roles("pc", "desk")
                call_defaults = roles("call" if split else "music", "mic")
                before = audio.use_route("mic", True, target)
                self.assertEqual(self.current, call_defaults)
                previous = audio.use_route("desk", False, target)
                self.assertEqual(self.current, roles("music", "desk"))
                audio.restore(previous)
                self.assertEqual(self.current, call_defaults)
                audio.restore(before)
                self.assertEqual(self.current, roles("pc", "desk"))

    def test_music_and_calls_ignore_other_pairs_and_reject_stale_selections(self):
        buds = winlink.Device(1, True, "TWS")
        pro = winlink.Device(2, True, "TWS Pro")
        enco = winlink.Device(3, True, winlink.MODEL)
        speaker = winlink.Device(4, True, "JBL Flip 6")
        pairs = [pro, speaker, enco, buds]
        for pair in pairs:
            self.endpoint(pair.key, f"Headphones ({pair.name})")
            if pair != speaker:
                self.endpoint(pair.key + "-in", f"Headset ({pair.name})", capture=True)
        self.current = roles(enco.key, enco.key + "-in")
        with patch.object(winlink, "paired_audio", return_value=pairs):
            selected = winlink.selected_pair(buds.key)
            self.assertFalse(selected.enco)
            for mic, calls in (
                (None, True),
                ("gone", False),
                (pro.key + "-in", True),
                (buds.key + "-in", False),
                (buds.key, False),
            ):
                with self.subTest(mic=mic, calls=calls), self.assertRaises(OSError):
                    audio.use_route(mic, calls, selected)
            self.api.SetDefaultDevice.assert_not_called()
            audio.use_route(buds.key + "-in", True, selected)
            self.assertEqual(self.current, roles(buds.key, buds.key + "-in"))
            audio.use_route(None, False, winlink.selected_pair(speaker.key))
            self.assertEqual(self.current, roles(speaker.key, buds.key + "-in"))
            pairs.remove(buds)
            self.assertIsNone(winlink.selected_pair(buds.key))

    def test_duplicate_or_disconnected_pair_cannot_route_or_change_volume(self):
        speaker = self.endpoint("speaker", "Speakers (JBL GO 3 Stereo)")
        self.api.GetSpeakers.return_value = speaker
        first = winlink.Device(1, True, "JBL GO 3")
        second = winlink.Device(2, True, "jbl go 3")
        offline = winlink.Device(1, False, first.name)
        with patch.object(winlink, "paired_audio", return_value=[first, second]):
            self.assertIsNone(winlink.selected_pair(""))
            duplicate = winlink.selected_pair(first.key)
            self.assertTrue(duplicate.ambiguous)
        for pair in (duplicate, offline):
            with self.subTest(pair=pair):
                self.assertIsNone(audio.default_output(pair))
                self.assertIsNone(audio.output_volume(pair, 60))
                with self.assertRaises(OSError):
                    audio.use_route(None, False, pair)
        self.api.SetDefaultDevice.assert_not_called()
        speaker.EndpointVolume.SetMasterVolumeLevelScalar.assert_not_called()

    def test_le_audio_uses_exact_render_id_only_and_follows_default_changes(self):
        name = f"Headphones ({winlink.MODEL})"
        other = self.endpoint("other", name)
        selected = self.endpoint("le", name)
        self.endpoint("capture", name, capture=True)
        self.endpoint("unplugged", name, state=8)
        for invalid in ("capture", "unplugged", "removed"):
            self.assertFalse(audio.selected_output(invalid).connected)
        device = audio.selected_output("le")
        self.assertTrue(device.connected)
        self.assertFalse(device.enco)
        self.assertEqual(device.key, "out:le")
        audio.use_route(None, False, device)
        self.assertEqual(self.current, roles("le"))
        self.api.GetSpeakers.return_value = selected
        selected.EndpointVolume.GetMasterVolumeLevelScalar.return_value = 0.4
        self.assertEqual(audio.output_volume(device, 40), 40)
        selected.EndpointVolume.SetMasterVolumeLevelScalar.assert_called_once_with(
            0.4, None
        )
        self.api.GetSpeakers.return_value = other
        self.assertIsNone(audio.output_volume(device, 70))
        other.EndpointVolume.SetMasterVolumeLevelScalar.assert_not_called()
        selected.GetState.return_value = 8
        with self.assertRaises(OSError):
            audio.use_route(None, False, device)
        self.assertEqual(self.api.SetDefaultDevice.call_count, 3)

    def test_music_requires_unique_stereo_and_all_playback_defaults(self):
        buds = winlink.Device(1, True, "TWS")
        self.endpoint("hfp", "Headset Earphone (TWS Hands-Free AG Audio)")
        with self.assertRaises(OSError):
            audio.use_route(None, False, buds)
        self.endpoint("first", "Headphones (TWS Stereo)")
        stale = self.endpoint("second", "Headphones (TWS Stereo)")
        with self.assertRaises(OSError):
            audio.use_route(None, False, buds)
        stale.GetState.return_value = 8
        del self.current[0, audio.ERole.eConsole]
        with self.assertRaises(OSError):
            audio.use_route(None, False, buds)
        self.api.SetDefaultDevice.assert_not_called()

    def test_partial_capture_defaults_allow_playback_only_and_block_capture_changes(
        self,
    ):
        buds = winlink.Device(1, True, "Pixel Buds Pro")
        self.endpoint("bt", "Headphones (Pixel Buds Pro)")
        self.endpoint("mic", "Headset (Pixel Buds Pro)", capture=True)
        self.endpoint("pc-mic", "Microphone Array", capture=True)
        self.current[1, audio.ERole.eMultimedia] = "pc-mic"
        with self.assertRaises(OSError):
            audio.use_route("mic", True, buds)
        with self.assertRaises(OSError):
            audio.use_route("pc-mic", False, buds)
        self.api.SetDefaultDevice.assert_not_called()
        before = self.current.copy()
        previous = audio.use_route(None, False, buds)
        self.assertEqual(self.current, before | roles("bt"))
        self.endpoints["pc"].GetState.return_value = 8
        with self.assertRaises(OSError):
            audio.restore(previous)
        self.assertEqual(self.api.SetDefaultDevice.call_count, 3)

    def test_default_changed_mid_switch_rolls_back_only_written_roles(self):
        self.endpoint("bt", "Speakers (JBL GO 3)")
        self.endpoint("hdmi", "Monitor (HDMI)")
        self.endpoint("desk", "Microphone Array", capture=True)
        self.current = roles("pc", "desk")
        multimedia = (0, audio.ERole.eMultimedia)
        self.current[multimedia] = "bt"

        def concurrent_switch(key, selected_roles):
            self.set_default(key, selected_roles)
            if key == "bt":
                self.current[multimedia] = "hdmi"

        self.api.SetDefaultDevice.side_effect = concurrent_switch
        with self.assertRaises(OSError):
            audio.use_route("desk", False, winlink.Device(1, True, "JBL GO 3"))
        self.assertEqual(self.current, roles("pc", "desk") | {multimedia: "hdmi"})

    def test_switched_default_prevents_timer_from_pausing_another_device(self):
        buds = winlink.Device(1, True, "TWS")
        endpoint = self.endpoint("bt", "Headphones (TWS)")
        self.api.GetSpeakers.side_effect = [endpoint, self.endpoints["pc"]]
        self.api.GetAllSessions.return_value = [SimpleNamespace(State=1, ProcessId=42)]
        with patch.object(audio, "app_identity", return_value="Example!Player"):
            self.assertFalse(audio.source_on_output("bt", "Example!Player", buds))

    def test_generic_and_disconnected_devices_cannot_open_enco_control_channel(self):
        enco = winlink.Device(1, True, winlink.MODEL)
        other = [
            winlink.Device(2, True, "OPPO Enco Buds3 Pro"),
            winlink.Device(3, True, "TWS i12"),
            winlink.Device(4, True, "JBL Flip 6"),
            winlink.Device(5, False, winlink.MODEL),
        ]
        with (
            patch.object(winlink, "paired_audio", return_value=[enco, *other]),
            patch.object(winlink, "socket") as transport,
            patch.object(winlink, "ws") as winsock,
        ):
            for pair in other:
                with self.subTest(pair=pair), self.assertRaises(OSError):
                    winlink.connect_control(pair.address)
            transport.socket.assert_not_called()
            winsock.connect.assert_not_called()

    def test_unverified_product_cannot_write_enco_settings_even_with_readings(self):
        for model in (None, MODEL_ID + 1, MODEL_ID):
            for name, value in (("eq", 1), ("game", 1), ("noise", 4), ("ring", 1)):
                with self.subTest(model=model, setting=name):
                    session = Session(1, Mock(), Mock())
                    session.channel = Mock()
                    report = session.report
                    report.model = model
                    report.capabilities = (1 << 35) - 1
                    report.eq, report.game, report.noise = 0, 0, 1
                    report.battery = {1: (50, False)}
                    session.requests.put((name, value))
                    session.step(1)
                    if model == MODEL_ID:
                        session.channel.sendall.assert_called_once()
                    else:
                        session.channel.sendall.assert_not_called()
