# Android earbud settings beyond build 17

Extend [More device settings](../../android/app/src/main/java/dev/encopod/DeviceGuide.kt) with exact-model help and the linked Android apps first. Keep the [existing hardware checks](../COMPATIBILITY.md#android-hardware-controls) for direct changes. A name can select instructions. Require a matching service, model-specific state and fresh readback before reporting a hardware change. This is public-source research only. No headset was tested in Enco Pod.

## Bluetooth evidence

**Best first candidates** are Space A40 and Tune Flex 2. Their authors published captures of ordinary settings traffic on paired devices. These are independent observations for the stated firmware. Neither establishes a brand-wide protocol.

| Model | What the evidence supports |
| --- | --- |
| soundcore Space A40 (A3936, 06.43) | [RFCOMM capture][a40] on `0cf12d31-fac3-4553-bd80-d6832e7b3936`. [Request state][frame] with `08 EE 00 00 00 01 01 0A 00 02`. Validate little-endian total length and byte sum modulo 256. For [noise control][mode], preserve the six-byte block and change only byte 0 (0 ANC, 1 transparency, 2 normal). The capture shows `06 81` acknowledged empty, then `06 01` with the actual block. Verify that update and reread. |
| JBL Tune Flex 2 (0.3.5.0) | [JblTray hardware test][jbltest] and [BLE capture][flex] show plaintext GATT service `65786365-6c70-6f69-6e74-2e636f6d0000`. Subscribe to suffix `0001`, write with response to `0002`. Read modes `AA 91 01 11`, expect subcommand `12`. Captured ANC on `AA 91 07 10 01 01 02 00 03 00`, all off `AA 91 01 13`. Confirm by querying again. |
| JBL Live Buds 3 (8.1.5) | [Airoha AB1577S report][live] shows a different serial path with RACE reads for noise (`0901`), battery (`0CD6`, `000B`) and balance (`0037`). Product ID was unknown. Keep this separate from Tune Flex 2 and Live Beam 3. |
| Google Pixel Buds Pro (release_5.9_signed) | [Maestro][maestro] uses `25e97ff7-24ce-4c4c-8951-f764a708f7b5` and framed RPC. [Setting map][pixelwire] and [device replies][pixelread] agree on multipoint 11, noise 13, active EQ 16 and saved EQ 18. Fields 27–29 and 37–38 returned errors. Limit this evidence to the first Pro. |
| Jabra Elite Active 75t and Elite 7 Active | [PairFree trials][jabramodels] cover these two. [Serial GNP reports][jabrawire] show `13/BE` selector `00` for capabilities and `01` for mode. Responses omit the selector, so correlate by sequence. No Elite 10 confirmation here. |

**Space A40 test fixture.** Both [first][a40] and [second][a40second] state replies are 153 bytes. Counting from zero in the 143-byte payload, bytes 117–122 are `02 30 01 00 01 00` in both. That matches the normal-mode update in the first capture. Treat this offset as specific to the recorded layout.

**Cross-brand limit.** Google defines [Fast Pair Message Stream][stream] and [Hearable Control][fp] group `08`. ANC Get `11` and Notify `13` require no message authentication code. A v2 notification contains version, supported modes, currently selectable modes and one current mode. Set `12` requires authentication and acknowledgement. Treat a valid notification as read-only evidence. Fast Pair support alone leaves this extension and app access unknown.

**Protected or unknown.** [AirPods use authenticated Classic L2CAP][applewire] and Beats chip families differ. [Redmi Buds 6 Play and 6 Lite][xiaomiwire] use session authentication. A [boAt Airdopes 800 report][boatread] lists Dolby, wear detection and multipoint reads over [protected BES][boatwire]. None establishes an unprotected settings path. The Noise, realme and Sennheiser sources below document user controls only.

## Controls people can use now

These are manufacturer instructions. Button assignments may have changed. App links identify the Android packages for launching or opening Google Play.

| Model | Shortcut or companion app |
| --- | --- |
| [AirPods Pro and AirPods 4 with ANC][apple] | Hold either stem until the chime to cycle enabled modes. Keep this hint off standard AirPods 4. |
| [Beats Fit Pro and Studio Buds +][beats] | [Beats][beatsApp] lets users assign Noise Control or voice assistant to each long press. Enabling volume control replaces those actions. |
| [Noise Master Buds][master] and [Master Buds 2][master2] | [Noise Audio][noiseApp] supports per-side touch assignments. On the original, four taps on either bud toggle spatial audio. |
| [Noise ALT Buds Open][alt] | Add `ALT Buds Open` and `Noise ALT Buds Open` to Noise Audio help for custom EQ, Find and gestures. Noise's model guide is more specific than its store listing. |
| [Noise ALT Buds S][alts] and [Noise Buds Solo][solo] | On basic S, hold either side 2 seconds for Game. On Pro, hold left for Game or right for ANC. On Solo, hold right 2 seconds from Basic for ANC. |
| [boAt Airdopes 800][ad800] | Hold left 3 seconds for Dolby versus Signature, right 3 seconds for BEAST versus Signature. [boAt Hearables][boatApp] lists the 800. |
| [boAt Airdopes 141 Elite ANC][ad141] | Hold right 3 seconds for off, ambient or ANC. Hold left 3 seconds for Signature or Balanced. Keep the full model suffix. |
| [JBL Live Beam 3][beam] | Adjust volume and EQ on the case screen. [JBL Headphones][jblApp] also lists Live Buds 3 and Tune Flex 2. |
| [soundcore Space A40][sc] | Hold either earbud 2 seconds for ANC, transparency or normal. Remap in [soundcore][scApp] under Controls. |
| [Redmi Buds 5 Pro][redmi] and [Xiaomi Buds 5 Pro][mi] | On Redmi, hold for ANC or transparency. [Xiaomi Earbuds][miApp] offers four EQ presets and custom EQ on Redmi, plus per-side gestures, wear detection and dual connection on Xiaomi Buds 5 Pro. |
| [Pixel Buds][pixel] | On Pixel phones running Android 10+, use Connected devices → gear beside the buds. Elsewhere use [Google Pixel Buds][pixelApp]. Pro, Pro 2 and 2a support ANC. A-Series has Adaptive Sound. Only Pro 2 in this group has Adaptive Audio. |
| [Jabra Elite 10][jabra] | Outside calls, press left to alternate ANC and HearThrough. In [Jabra Sound+][jabraApp], add Off under Headset settings → General or remap buttons under MyControls. |
| [realme Buds Air 5 Pro][real] | [realme Link][realApp] offers ANC and bass enhancement. |
| Sennheiser MOMENTUM True Wireless 3 and 4 | [Smart Control Plus][sennApp] lists both. Check the connected model for EQ, noise control and transparency options. |

[a40]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/soundcore/reports/A3936_06.43.txt#L13-L57
[a40second]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/soundcore/reports/A3936_06.43.txt#L101-L108
[frame]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/soundcore/PROTOCOL.md#L45-L57
[mode]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/soundcore/PROTOCOL.md#L229-L242
[jbltest]: https://github.com/emperorbug46/JblTray/blob/5ccf929/README.md#L92-L99
[flex]: https://github.com/emperorbug46/JblTray/blob/5ccf929/PROTOCOL.md#L6-L45
[live]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/jbl/reports/20F1_v8.1.5.txt#L1-L24
[maestro]: https://github.com/qzed/pbpctrl/blob/2620367/libmaestro/src/lib.rs#L1-L15
[pixelwire]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/pixel/PROTOCOL.md#L111-L153
[pixelread]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/pixel/reports/allegro_release_5.9.txt#L10-L42
[jabramodels]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/devices/jabra.md#L3-L14
[jabrawire]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/jabra/PROTOCOL.md#L33-L79
[stream]: https://developers.google.com/nearby/fast-pair/specifications/extensions/messagestream
[fp]: https://developers.google.com/nearby/fast-pair/specifications/extensions/hearablecontrols
[applewire]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apple/PROTOCOL.md#L22-L28
[xiaomiwire]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/xiaomi/PROTOCOL.md#L19-L21
[boatread]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/boat/reports/airdopes_800_issue521.txt#L6-L24
[boatwire]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/android/protocol/src/main/kotlin/io/github/omegadestroyer/pairfree/protocol/boat/BoatBesTalk.kt#L40-L46
[apple]: https://support.apple.com/guide/airpods/switch-between-listening-modes-dev9812f5cc3/web
[beats]: https://support.apple.com/guide/beats/change-press-and-hold-settings-dev50d3a7815/web
[beatsApp]: https://play.google.com/store/apps/details?id=com.apple.bnd
[master]: https://support.gonoise.com/support/solutions/articles/47001271995-app
[master2]: https://support.gonoise.com/support/solutions/articles/47001286539-touch-controls-master-buds-2
[noiseApp]: https://play.google.com/store/apps/details?id=com.noise.audio
[alt]: https://support.gonoise.com/support/solutions/articles/47001301969-features-alt-buds-open
[alts]: https://support.gonoise.com/support/solutions/articles/47001302724-controls-functionality-alt-buds-s
[solo]: https://support.gonoise.com/support/solutions/articles/47001174126-how-do-i-activate-anc-mode-on-my-solo-earbuds-
[ad800]: https://support.boat-lifestyle.com/articles/airdopes-true-wireless/airdopes-800/65f00f51ef875e3cd60bd8c1
[boatApp]: https://play.google.com/store/apps/details?id=com.boAt.hearables
[ad141]: https://support.boat-lifestyle.com/articles/airdopes-true-wireless/141-elite-anc/68cba90ca7a05751a1ace6e5
[beam]: https://www.jbl.com/LIVEBEAM3.html/
[jblApp]: https://play.google.com/store/apps/details?id=jbl.stc.com
[sc]: https://www.soundcore.com/products/space-a40-a3936011
[scApp]: https://play.google.com/store/apps/details?id=com.oceanwing.soundcore
[redmi]: https://www.mi.com/us/product/redmi-buds-5-pro/
[mi]: https://www.mi.com/global/support/faq/details/KA-539460/
[miApp]: https://play.google.com/store/apps/details?id=com.mi.earphone
[pixel]: https://support.google.com/googlepixelbuds/answer/7685360?hl=en
[pixelApp]: https://play.google.com/store/apps/details?id=com.google.android.apps.wearables.maestro.companion
[jabra]: https://www.jabra.com/_/media/Jabra_VXi_Product-Documentation/Jabra-Elite-10/User-Manuals/RevB/Jabra-Elite10-User-Manual_EN_English_RevB.pdf#page=23
[jabraApp]: https://play.google.com/store/apps/details?id=com.jabra.moments
[real]: https://www.realme.com/in/realme-buds-air-5-pro
[realApp]: https://play.google.com/store/apps/details?id=com.realme.link
[sennApp]: https://play.google.com/store/apps/details?id=com.sonova.chb.control
