"""Offline checks for overlapping Windows playback and microphone labels."""

import unittest
from unittest.mock import patch

import winlink


class DeviceNames(unittest.TestCase):
    def test_live_profile_suffix_collisions_block_both_pairs(self):
        for suffix in ("Stereo", "Hands-Free", "Hands-Free AG Audio"):
            pairs = [
                winlink.Device(11, True, "TWS"),
                winlink.Device(12, True, f"tws {suffix}"),
            ]
            with patch.object(winlink, "paired_audio", return_value=pairs):
                for pair in pairs:
                    with self.subTest(suffix=suffix, key=pair.key):
                        selected = winlink.selected_pair(pair.key)
                        self.assertEqual(selected.key, pair.key)
                        self.assertFalse(
                            selected.matches("id", f"Headset (TWS {suffix})")
                        )

    def test_auto_selected_enco_keeps_identity_during_collision(self):
        enco = winlink.Device(11, True, winlink.MODEL)
        other = winlink.Device(12, True, f"{winlink.MODEL} Stereo")
        with patch.object(winlink, "paired_audio", return_value=[other, enco]):
            selected = winlink.selected_pair("")
            self.assertTrue(selected.enco)
            self.assertFalse(selected.matches("id", f"Headphones ({other.name})"))

    def test_disconnected_alias_and_distinct_model_do_not_block_routing(self):
        pairs = [
            winlink.Device(11, True, "TWS"),
            winlink.Device(12, False, "TWS Stereo"),
            winlink.Device(13, True, "TWS Pro"),
        ]
        with patch.object(winlink, "paired_audio", return_value=pairs):
            selected = winlink.selected_pair("bt:11")
            self.assertTrue(selected.matches("id", "Headphones (TWS Stereo)"))
            self.assertTrue(selected.matches("mic", "Headset (TWS Hands-Free)"))
            self.assertFalse(selected.matches("other", "Headphones (TWS Pro)"))
