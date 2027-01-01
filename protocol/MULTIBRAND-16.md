# Enco Pod Android battery and model evidence for build 16

## Why Nord Buds 4 can play audio with no battery reading

**Test whether waiting for the product ID prevents the battery query.** In [build 15][en-hey], the OnePlus reader waits for a successful `8103` product reply before sending `0106` for battery. A silent ID query can consume the entire [four-second battery timeout][en-hw]. The [standard fallback][en-bat] then needs a separate reading. Audio alone does not establish which step failed. The affected phone’s trace and firmware are unknown. This review used public documentation and source code only. Command IDs, bitmasks and byte strings below are hexadecimal. Offsets and percentages are decimal.

[OnePlus India][one-spec] lists Bluetooth 6.1, AAC and SBC, BLE, SPP, HFP, A2DP, AVRCP, Fast Pair, Swift Pair and dual connection. Rated capacities are 62 mAh per bud and 530 mAh for the case. The [product guide][one-guide] covers ANC, transparency, touch controls, Balanced, Serenade and Bass Mode presets, custom EQ and BassWave. Neither page specifies battery packets.

| Identifier | Evidence and limits |
| --- | --- |
| `OnePlus Nord Buds 4` | Exact Bluetooth name in [QuickBuds reports][nord-a]. [Reliance Digital][retail] lists `E522A` as the retail model. I could not confirm that code in the OnePlus specifications. Keep it out of Bluetooth matching. |
| `067014` | Both the [QuickBuds catalog][nord-id] and [Enco Pod][en-model] use it. The [table legend][id-legend] and [model row][ids] mark it as a log header ID only. The [little-endian decoder][q-decode] would interpret `00 14 70 06` as this ID. That byte string is derived. The reports below contain no such reply. |
| Other models | [Nord Buds 4 Pro][ids] is `066814` and [OnePlus Buds 4][buds-id] is `065414`. Keep all three profiles separate. |

All **11** QuickBuds entries with the exact Bluetooth name `OnePlus Nord Buds 4` record `8100` with bitmap `FF 77 D0 AB 45 14 02 8E`, battery `8106` and push `0204` with event `01`. **None record `8103` or a connection-level product ID.** Ten report firmware `v116.116.101` and one omits it. None identifies the socket UUID. These are report entries, potentially from the same owner. The [owner summary][q-os] identifies Windows for this model. The [extraction code][q-collect] records received command IDs. Missing entries cannot establish whether a request reached the buds. See reports [80][nord-a], [175][nord-b], [194][nord-c], [315–316][nord-d], [321, 322, 324, 325][nord-e], [328][nord-f] and [405][nord-g].

### Proposed battery-only check

1. Require the [selected bonded audio route outside calls][en-hw], the exact normalized device name and the [existing RFCOMM service][en-uuid] `0000079a-d102-11e1-9b23-00025b00a5a5` in the service list. This is the [family's first candidate][q-transport]. Its use on this particular Nord remains unconfirmed. Skip generic serial channels.
2. Use [`0100` for the handshake and `0103` for product ID][q-commands] with separate sequence numbers. QuickBuds [spaces its initial queries 200 ms apart][q-start]. Use a bounded wait for `8103`. Reject an explicit mismatch, malformed reply or negative status. If **only the ID reply is missing**, require the exact successful `8100` bitmap above for the initial test and allow just the battery read. This deliberately leaves other firmware unverified. Neither the bitmap nor a battery response establishes identity for controls. [QuickBuds proceeds without waiting for a missing ID][q-init] and [queues the battery query][q-query]. That client also subscribes to notifications. The minimal exchange without subscriptions still needs testing.
3. [QuickBuds tests][q-packet] encode an empty `0106` request as `AA 07 00 00 06 01 F0 00 00`. `F0` is that client's convention. [Correlate command and sequence][q-seq] on the same socket. Require a valid [frame length][q-frame] and `8106` body `00 count (part raw)…`. For a separate [`0204` push][q-event], [event code `01`][q-push] precedes the count and pairs. Never use the event as an ID or command acknowledgement.
4. Require one to three distinct parts and an exact pair count. [Map `01` to left, `02` to right and `03` to case][q-cell]. Use `raw & 0x7F` for level and bit 7 for charging on a valid level. For this protocol leave zero, values above 100 and missing cells unknown. [Decoder tests][q-test] include reordered parts, `FF` and truncated lists. The [Nord reports][nord-d] show charging flags on buds. Do not infer case charging or a fresh case level from the lid position.

Keep settings behind their own checks. [Read commands][q-read] cover current noise mode (`010C 01 01`), switches (`010D`) and current EQ (`010F`). [The decoder][q-anc] reads a little-endian noise mask. The [report table][q-mask] and [Nord model slots][nord-id] distinguish reported values from setter positions. For instance, Off and transparency are reported as `0008` and `0100` in the family table. [Build 15][en-mode] reuses a single byte list for both directions. Keep control writes disabled when the product ID is missing.

## boAt

[boAt Hearables][boat-play] lists supported devices and varies controls by product. [PairFree's service table][boat-table] distinguishes WuQi, BES, Airoha, Bluetrum and other families. The sources give no universal boAt product ID or battery request.

| Model | What a reader can use |
| --- | --- |
| [Nirvana Ion ANC][ion] | boAt documents ANC, ambient mode, adaptive EQ and in-ear detection. For the [WuQi variant][wuqi-model], the [tested macOS client][wuqi-tested] selects [RFCOMM `7034`][wuqi-sdp], expanded as `00007034-0000-1000-8000-00805f9b34fb` in the [service list][boat-uuids]. This is the strongest boAt candidate for a narrow read-only test. |
| [Nirvana Ion][ion-base] | A [reported service list][ion-report] for the base model omits `7034` even though a [catalog][boat-table] proposes WuQi. Skip the profile without the exact service. |
| [Airdopes 800][ad800] | boAt documents both earbud levels in Hearables. A [service report][ad-sdp] includes `66666666-6666-6666-6666-666666666666`. A separate [Android 15 report][ad-report] records BES, levels `100/90/13` and settings including Dolby, in-ear and multipoint. [PairFree][bes-read] requires a BES session before [component reads][bes-cells] for left, right and case. One report with unknown firmware does not validate the 800 HiDef or any settings changes. |
| [Airdopes Flex 454 ANC][flex] and Nirvana Space | Both [Flex][flex-sdp] and [Space][space-sdp] service lists contain `00000000-0000-0000-0099-aabbccddeeff`. PairFree lists both as [Airoha awaiting tests][airoha]. A shared UUID alone cannot establish compatible chip commands. |
| Airdopes 141 | Appears in the [official app list][boat-play]. Two community reviews identify [no device controls][boat-141] for the [base 141][boat-141b]. Keep generic battery and phone features available. |

For **Nirvana Ion ANC with `7034` only**, the [tested read][wuqi-test-read] is `08 EE 00 00 00 01 05 0A 00 06`. Allowlist that exact frame. **Preserve the order of the command bytes.** The author [reports a factory reset][wuqi-warning] from the command with those bytes reversed. The [frame description][wuqi-frame] and [client code][wuqi-code] support checking reply prefix `09 FF 00 00 01`, command bytes `01 05`, total length and low byte of the preceding bytes' sum. [Nirvana Control][wuqi-cells] reads left, right and optional case from byte offsets 9, 10 and 11. For a conservative parser, accept only 12 or 13 bytes, with `00` at byte 8. Show only 1–100% per component. A zero case value was observed with both buds out. Keep it unknown. These rules still need an Android capture.

## Noise

[Noise Audio][noise-play] advertises device and case battery, EQ, ANC, transparency and gesture controls on supported products. Its listing singles out Master Buds. Noise's own model guides also document the app for Master Buds 2 and Master Buds Open.

| Product | Pairing labels from Noise | Verified user route |
| --- | --- | --- |
| Master Buds | [`Noise Buds 1`][noise-one] | [Bluetooth settings or Noise Audio Home][noise-power]. [The app guide][noise-features] covers ANC, transparency, EQ, Find and per-side gesture assignments. |
| Master Buds 2 | [`Master Buds 2`][noise-two] or [`Noise Master Buds 2`][noise-two-app] | [Battery in Settings or the app][noise-two-bat] and [custom touch actions][noise-two-touch]. |
| Master Buds Open | [`Master Buds Open`][noise-open] or [`Noise Master Buds Open`][noise-open-app] | [Bluetooth reports in 10% steps, with another view in the app][noise-open-bat]. Preserve the reported resolution. |

Use these names to suggest the appropriate help page. The cited guides provide no verified numeric Bluetooth product ID, service UUID, packet decoder or write protocol. I found no basis to reuse a Bose profile from the [tuning credit][noise-play] or to extend app support to every Noise Buds model.

## Samsung Galaxy Buds

[Samsung India][sm-models] gives the product codes below. [GalaxyBudsClient][sm-lookup] also looks for SDP UUID `d908aab5-7a90-4cbe-8641-86a553dbXXXX` and interprets `XXXX` as a big-endian hexadecimal device ID. The table gives **one example per model**, converted from its [variant table][sm-ids]. [Samsung’s original Buds, Buds+ and later models use different transport groups][sm-services]. Different colors can have different IDs. Match only known variants and reject conflicts. The source marks some additional values as unknown or unreleased. Keep the device ID separate from the RFCOMM service and the Bluetooth name suffix.

| Galaxy model | Samsung code | Example `XXXX` | [Serial service][sm-uuid] | Android component on Google Play |
| --- | --- | --- | --- | --- |
| Buds | SM-R170 | `0101` | Legacy | [`com.samsung.accessory.fridaymgr`][sm-first] |
| Buds+ | SM-R175 | `0102` | SPP | [`com.samsung.accessory.popcornmgr`][sm-plus] |
| Buds Live | SM-R180 | `0116` | SPP | [`com.samsung.accessory.neobeanmgr`][sm-live] |
| Buds Pro | SM-R190 | `012A` | SPP | [`com.samsung.accessory.atticmgr`][sm-pro] |
| Buds2 | SM-R177 | `0139` | New | [`com.samsung.accessory.berrymgr`][sm-two] |
| Buds2 Pro | SM-R510 | `0146` | New | [`com.samsung.accessory.zenithmgr`][sm-two-pro] |
| Buds FE | SM-R400 | `014A` | New | [`com.samsung.accessory.pearlmgr`][sm-fe] |
| Buds Core | SM-R410 | `0142` | New | [`com.samsung.accessory.pianomgr`][sm-core] |
| Buds3 | SM-R530 | `014D` | New | [`com.samsung.accessory.jellymgr`][sm-three] |
| Buds3 Pro | SM-R630 | `0154` | New | [`com.samsung.accessory.paranmgr`][sm-three-pro] |
| Buds3 FE | SM-R420 | `015B` | New | [`com.samsung.accessory.gemstonemgr`][sm-three-fe] |
| Buds4 | SM-R540 | `0163` | New | [`com.samsung.accessory.budsunitemgr`][sm-four] |
| Buds4 Pro | SM-R640 | `0167` | New | [`com.samsung.accessory.budsunitemgr`][sm-four] |
| Buds On | SM-U600 | `016B` | [New][sm-on] | No separate package verified |

[GalaxyBudsClient's model metadata][sm-fw] uses `SM-R400N` for the FE firmware pattern. Its [service constants][sm-uuid] and [QuickBuds comparison][sm-services] give legacy `00001102-0000-1000-8000-00805f9b34fd`, SPP `00001101-0000-1000-8000-00805f9b34fb` and new `2e73a4ad-332d-41fc-90e2-16bef06523f2`. Implementations disagree on SPP for Buds2, Buds2 Pro and Buds3 Pro. Require an advertised compatible service and a validated frame. Treat Buds On as identification only. It falls outside the [build 15 allowlist][en-galaxy].

### Read the status the buds already send

[Build 15][en-status] waits for extended status. [QuickBuds][sm-services] reports that the buds also push basic status on connection. Listen before sending anything. Check [legacy `FE…EE` or newer `FD…DD` framing and CRC-16/XMODEM][sm-frame]. Validate the [declared size and end marker][sm-decode]. Ignore fragments unless reassembled. The following [message IDs][sm-msg] use zero-based payload offsets after the message ID.

| Message | Left, right | Case | Other fields |
| --- | --- | --- | --- |
| [`60` basic status][sm-basic] | `1, 2` | Absent on original Buds, `6` on Buds+ and later | Require at least six payload bytes for original Buds and seven for later models. Where present and supported, byte `7` uses masks `10` left, `04` right and `01` case for charging. [The Buds2 profile has a charging revision check][sm-rev]. |
| [`61` extended status][sm-extended] | `2, 3` | [`7` on Buds+ and later][sm-case]. Original Buds use `7` for ambient sound. | Buds+ puts EQ at `11`. [Live and later][sm-eq] use `9`. [Byte `12`][sm-mode] is a Boolean ANC field on Live and a [mode enum][sm-enum] on compatible later models. |

Keep battery independent of controls. For these Samsung packets, [QuickBuds suppresses zero and out-of-range readings][sm-missing]. GalaxyBudsClient's [Buds+ test][sm-plus-test] has case `101` and its [Buds4 Pro test][sm-four-test] has case `0`. Never clamp these to a full or empty case. The [eight existing fixture replays][replays] cover extended status only. They do not validate every model in the table or a write path.

## Android support links and fallbacks

| Device | Where to send the user |
| --- | --- |
| OnePlus Nord Buds 4 | [OnePlus footnote 15][one-guide] directs OxygenOS 12+ users to Bluetooth → OnePlus Nord Buds 4 → Earbuds Function. [Wireless Earphones][sys-play] (`com.oplus.melody`) is the system app. For other Android 8+ phones use [HeyMelody][hey-play] (`com.heytap.headset`). Both listings describe bud and case levels. [OnePlus Buds][old-play] (`com.oneplus.twspods`) is limited to OxygenOS 11 and gives no Nord Buds 4 compatibility guarantee. |
| boAt | [boAt Hearables][boat-play] (`com.boAt.hearables`, including the capital A). Check its supported devices list and the model guides above. |
| Noise | [Noise Audio][noise-play] (`com.noise.audio`) for the documented models above. |
| Samsung | [Galaxy Wearable][sm-play] (`com.samsung.android.app.watchmanager`) shows [bud and, on newer models, case levels][sm-battery]. [One UI 8][sm-ui] places controls in Settings → Connections → Bluetooth → gear beside the buds. Samsung lists [Galaxy Buds][sm-four] for Buds4 and later and [also documents Wearable][sm-four-page] for other Android phones. Older [manager components][sm-three-pro] depend on Wearable. Avoid launching a plugin as the entry point. |

- [`getUuids()`][uuid-cache] returns cached services. On a manual check with missing UUIDs, [`fetchUuidsWithSdp()`][uuid-fetch] can request discovery. Match `ACTION_UUID` to the selected device, set a timeout and recheck the route. Android may return cached results on errors.
- Android 16 marks [`getBatteryLevel()`][api-level] as a system API and requires privileged access to [metadata][api-meta]. The Bluetooth service [suppresses repeated levels][api-change] and [broadcasts changes][api-broadcast]. [Enco Pod's receiver][en-recv] can miss an initial value. Distinguish a missing report from a discharged device.
- When a [Battery Service `180F`, Battery Level `2A19`][api-bas] read succeeds, accept [one byte][en-bas] from [0 through 100][bas]. Zero is valid here. Show an unlabeled value as **Device**. Use explicit descriptors to disambiguate multiple instances. [Fast Pair component battery][fp] is optional and can be intermittent. A nearby advertisement alone cannot identify the selected pair.

For an offline regression test, replay a successful Nord handshake with a silent product query and a valid battery reply. The [upstream test payload][q-test] `00 03 02 50 01 D0 03 FF` should give 80% on each bud, charging on the left and no case level. That fixture comes from a different model. Check that mismatched IDs, malformed counts, duplicate parts, stale sequences and device switches cannot publish levels. Also test a Samsung basic status without extended status and verify that the boAt reader cannot emit any frame outside its battery allowlist. These are proposed tests. No device commands were sent in this review.

[en-hey]: https://github.com/Lalitkishore2/enco-pod/blob/49c78644fce9ce70eed04685d5a222290879a5b8/android/app/src/main/java/dev/encopod/HeyProfile.kt#L67-L97
[en-hw]: https://github.com/Lalitkishore2/enco-pod/blob/49c78644fce9ce70eed04685d5a222290879a5b8/android/app/src/main/java/dev/encopod/HardwareControls.kt#L28-L65
[en-bat]: https://github.com/Lalitkishore2/enco-pod/blob/49c78644fce9ce70eed04685d5a222290879a5b8/android/app/src/main/java/dev/encopod/StandardBattery.kt#L115-L150
[one-spec]: https://www.oneplus.in/oneplus-nord-buds-4/specs
[one-guide]: https://www.oneplus.in/oneplus-nord-buds-4
[nord-a]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/model-facts.json#L91
[retail]: https://www.reliancedigital.in/product/one-plus-nord-buds-4-e522a-true-wireless-earbuds-stellar-black-mqq9ba-10201643
[nord-id]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/app/src/main/assets/models.json#L140
[en-model]: https://github.com/Lalitkishore2/enco-pod/blob/49c78644fce9ce70eed04685d5a222290879a5b8/android/app/src/main/java/dev/encopod/HeyProfile.kt#L28-L37
[id-legend]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/OPPO-PROTOCOL.md#L39-L44
[ids]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/OPPO-PROTOCOL.md#L65-L69
[q-decode]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/core/src/msg.rs#L242-L252
[buds-id]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/OPPO-PROTOCOL.md#L53-L54
[q-os]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/MODELS.md#L33-L37
[q-collect]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/scripts/model-table.py#L216-L225
[nord-b]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/model-facts.json#L169
[nord-c]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/model-facts.json#L188
[nord-d]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/model-facts.json#L286-L287
[nord-e]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/model-facts.json#L292-L295
[nord-f]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/model-facts.json#L298
[nord-g]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/model-facts.json#L367
[en-uuid]: https://github.com/Lalitkishore2/enco-pod/blob/49c78644fce9ce70eed04685d5a222290879a5b8/android/app/src/main/java/dev/encopod/Protocol.kt#L48
[q-transport]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/OPPO-PROTOCOL.md#L202-L222
[q-commands]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/core/src/cmd.rs#L13-L15
[q-start]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/core/src/oppo/driver.rs#L514-L519
[q-init]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/core/src/oppo/driver.rs#L801-L813
[q-query]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/core/src/oppo/driver.rs#L819-L843
[q-packet]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/core/src/cmd.rs#L279-L285
[q-seq]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/OPPO-PROTOCOL.md#L297-L311
[q-frame]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/OPPO-PROTOCOL.md#L244-L260
[q-event]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/core/src/msg.rs#L8
[q-push]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/core/src/msg.rs#L488-L494
[q-cell]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/OPPO-PROTOCOL.md#L726-L735
[q-test]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/core/src/oppo/protocol.rs#L220-L233
[q-read]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/core/src/cmd.rs#L68-L80
[q-anc]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/core/src/msg.rs#L351-L360
[q-mask]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/OPPO-PROTOCOL.md#L844-L858
[en-mode]: https://github.com/Lalitkishore2/enco-pod/blob/49c78644fce9ce70eed04685d5a222290879a5b8/android/app/src/main/java/dev/encopod/HeyProfile.kt#L97-L117
[boat-play]: https://play.google.com/store/apps/details?id=com.boAt.hearables
[boat-table]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/boat/PROTOCOL.md#L5-L18
[ion]: https://support.boat-lifestyle.com/articles/airdopes-true-wireless/nirvana-ion-anc/65e9a7ad24f50f1c579930ff
[wuqi-model]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/boat/commands.json#L963-L970
[wuqi-tested]: https://github.com/bezalelsamuel/boat-tws-commands/blob/ebf6303fe19b89316e18c1150276ffa29f8ccb83/chipsets/wuqi.md#L7-L13
[wuqi-sdp]: https://github.com/bezalelsamuel/nirvana-control/blob/efb5d5cbd5ac897888f74841151988f140fe4d75/Sources/BoatMenuBar/Wuqi/RFCOMMConnection.swift#L372-L405
[boat-uuids]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/boat/commands.json#L2-L9
[ion-base]: https://support.boat-lifestyle.com/articles/airdopes-true-wireless/nirvana-ion/6458a5dd00e2cd436025de9c
[ion-report]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/boat/reports/unlisted_nirvana_ion_issue336.txt#L3-L8
[ad800]: https://support.boat-lifestyle.com/articles/airdopes-true-wireless/airdopes-800/65f00f51ef875e3cd60bd8c1
[ad-sdp]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/boat/reports/unlisted_airdopes_800_issue226.txt#L3-L8
[ad-report]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/boat/reports/airdopes_800_issue521.txt#L6-L24
[bes-read]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/android/protocol/src/main/kotlin/io/github/omegadestroyer/pairfree/protocol/boat/BoatBesTalk.kt#L77-L107
[bes-cells]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/android/protocol/src/main/kotlin/io/github/omegadestroyer/pairfree/protocol/boat/BoatBesTalk.kt#L185-L195
[flex]: https://support.boat-lifestyle.com/articles/airdopes-true-wireless/airdopes-flex-454-anc/646615531cccae5b9e42799f
[flex-sdp]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/boat/reports/unlisted_airdopes_flex_454_anc_issue146.txt#L3-L8
[space-sdp]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/boat/reports/unlisted_nirvana_space_issue126.txt#L3-L8
[airoha]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/devices/boat.md#L56-L59
[boat-141]: https://github.com/bezalelsamuel/boat-tws-commands/blob/ebf6303fe19b89316e18c1150276ffa29f8ccb83/README.md#L62
[boat-141b]: https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/boat/PROTOCOL.md#L129-L132
[wuqi-test-read]: https://github.com/bezalelsamuel/boat-tws-commands/blob/ebf6303fe19b89316e18c1150276ffa29f8ccb83/chipsets/wuqi.md#L30-L39
[wuqi-warning]: https://github.com/bezalelsamuel/nirvana-control/blob/efb5d5cbd5ac897888f74841151988f140fe4d75/Sources/BoatMenuBar/Wuqi/WuqiProtocol.swift#L37-L42
[wuqi-frame]: https://github.com/bezalelsamuel/boat-tws-commands/blob/ebf6303fe19b89316e18c1150276ffa29f8ccb83/chipsets/wuqi.md#L15-L24
[wuqi-code]: https://github.com/bezalelsamuel/nirvana-control/blob/efb5d5cbd5ac897888f74841151988f140fe4d75/Sources/BoatMenuBar/Wuqi/WuqiProtocol.swift#L11-L35
[wuqi-cells]: https://github.com/bezalelsamuel/nirvana-control/blob/efb5d5cbd5ac897888f74841151988f140fe4d75/Sources/BoatMenuBar/DeviceManager.swift#L679-L697
[noise-play]: https://play.google.com/store/apps/details?id=com.noise.audio
[noise-one]: https://support.gonoise.com/support/solutions/articles/47001271990-pairing-connection-noise-master-buds-truly-wireless-earbuds
[noise-power]: https://support.gonoise.com/support/solutions/articles/47001271991-power-supply
[noise-features]: https://support.gonoise.com/support/solutions/articles/47001271995-app
[noise-two]: https://support.gonoise.com/support/solutions/articles/47001286514-unable-to-pair-with-mobile-laptop-master-buds-2
[noise-two-app]: https://support.gonoise.com/support/solutions/articles/47001286530-unable-to-connect-master-buds-2
[noise-two-bat]: https://support.gonoise.com/support/solutions/articles/47001286522-fast-discharging-master-buds-2
[noise-two-touch]: https://support.gonoise.com/support/solutions/articles/47001286539-touch-controls-master-buds-2
[noise-open]: https://support.gonoise.com/support/solutions/articles/47001308034-unable-to-pair-with-mobile-laptop-master-buds-open
[noise-open-app]: https://support.gonoise.com/support/solutions/articles/47001308066-unable-to-connect-master-buds-open
[noise-open-bat]: https://support.gonoise.com/support/solutions/articles/47001308051-fast-discharging-master-buds-open
[sm-models]: https://www.samsung.com/in/support/mobile-devices/wearing-the-galaxy-buds/
[sm-lookup]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Model/Specifications/DeviceSpecHelper.cs#L32-L48
[sm-ids]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Model/Constants.cs#L238-L308
[sm-uuid]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Model/Constants.cs#L14-L19
[sm-first]: https://play.google.com/store/apps/details?id=com.samsung.accessory.fridaymgr
[sm-plus]: https://play.google.com/store/apps/details?id=com.samsung.accessory.popcornmgr
[sm-live]: https://play.google.com/store/apps/details?id=com.samsung.accessory.neobeanmgr
[sm-pro]: https://play.google.com/store/apps/details?id=com.samsung.accessory.atticmgr
[sm-two]: https://play.google.com/store/apps/details?id=com.samsung.accessory.berrymgr
[sm-two-pro]: https://play.google.com/store/apps/details?id=com.samsung.accessory.zenithmgr
[sm-fe]: https://play.google.com/store/apps/details?id=com.samsung.accessory.pearlmgr
[sm-core]: https://play.google.com/store/apps/details?id=com.samsung.accessory.pianomgr
[sm-three]: https://play.google.com/store/apps/details?id=com.samsung.accessory.jellymgr
[sm-three-pro]: https://play.google.com/store/apps/details?id=com.samsung.accessory.paranmgr
[sm-three-fe]: https://play.google.com/store/apps/details?id=com.samsung.accessory.gemstonemgr
[sm-four]: https://play.google.com/store/apps/details?id=com.samsung.accessory.budsunitemgr
[sm-on]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Model/Specifications/BudsOnDeviceSpec.cs#L31-L36
[sm-fw]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Model/Constants.cs#L203-L234
[sm-services]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/SAMSUNG-PROTOCOL.md#L19-L36
[en-galaxy]: https://github.com/Lalitkishore2/enco-pod/blob/49c78644fce9ce70eed04685d5a222290879a5b8/android/app/src/main/java/dev/encopod/GalaxyProfile.kt#L6-L24
[en-status]: https://github.com/Lalitkishore2/enco-pod/blob/49c78644fce9ce70eed04685d5a222290879a5b8/android/app/src/main/java/dev/encopod/GalaxyProfile.kt#L60-L80
[sm-frame]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/SAMSUNG-PROTOCOL.md#L38-L56
[sm-decode]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Message/SppMessage.cs#L134-L183
[sm-msg]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Message/SppMessageEnums.cs#L125-L128
[sm-basic]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Message/Decoder/StatusUpdateDecoder.cs#L40-L97
[sm-rev]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Model/Specifications/Buds2DeviceSpec.cs#L34
[sm-extended]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Message/Decoder/ExtendedStatusUpdateDecoder.cs#L215-L233
[sm-case]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Message/Decoder/ExtendedStatusUpdateDecoder.cs#L292-L300
[sm-eq]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Message/Decoder/ExtendedStatusUpdateDecoder.cs#L338-L342
[sm-mode]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Message/Decoder/ExtendedStatusUpdateDecoder.cs#L394-L401
[sm-enum]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient/Model/Constants.cs#L368-L378
[sm-missing]: https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/SAMSUNG-PROTOCOL.md#L91-L93
[sm-plus-test]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient.Tests/BudsPlus/ExtendedStatusUpdateTests.cs#L16-L35
[sm-four-test]: https://github.com/ThePBone/GalaxyBudsClient/blob/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient.Tests/Buds4Pro/ExtendedStatusUpdateTests.cs#L146-L161
[replays]: https://github.com/Lalitkishore2/enco-pod/blob/49c78644fce9ce70eed04685d5a222290879a5b8/VERIFICATION.md#L53-L58
[sys-play]: https://play.google.com/store/apps/details?id=com.oplus.melody
[hey-play]: https://play.google.com/store/apps/details?id=com.heytap.headset
[old-play]: https://play.google.com/store/apps/details?id=com.oneplus.twspods
[sm-play]: https://play.google.com/store/apps/details?id=com.samsung.android.app.watchmanager
[sm-battery]: https://www.samsung.com/us/support/answer/ANS10001314/
[sm-ui]: https://www.samsung.com/us/support/answer/ANS10007054/
[sm-four-page]: https://www.samsung.com/us/audio-sound/galaxy-buds4/
[uuid-cache]: https://developer.android.com/reference/android/bluetooth/BluetoothDevice#getUuids()
[uuid-fetch]: https://developer.android.com/reference/android/bluetooth/BluetoothDevice#fetchUuidsWithSdp()
[api-level]: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/tags/android-16.0.0_r1/framework/java/android/bluetooth/BluetoothDevice.java#1889
[api-meta]: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/tags/android-16.0.0_r1/framework/java/android/bluetooth/BluetoothDevice.java#3432
[api-change]: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/tags/android-16.0.0_r1/android/app/src/com/android/bluetooth/btservice/RemoteDevices.java#961
[api-broadcast]: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/tags/android-16.0.0_r1/android/app/src/com/android/bluetooth/btservice/RemoteDevices.java#1010
[en-recv]: https://github.com/Lalitkishore2/enco-pod/blob/49c78644fce9ce70eed04685d5a222290879a5b8/android/app/src/main/java/dev/encopod/StandardBattery.kt#L35-L56
[api-bas]: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/tags/android-16.0.0_r1/android/app/src/com/android/bluetooth/bas/BatteryStateMachine.java#60
[en-bas]: https://github.com/Lalitkishore2/enco-pod/blob/49c78644fce9ce70eed04685d5a222290879a5b8/android/app/src/main/java/dev/encopod/StandardBattery.kt#L21-L27
[bas]: https://www.bluetooth.com/wp-content/uploads/Files/Specification/HTML/BAS_v1.1/out/en/index-en.html
[fp]: https://developers.google.com/nearby/fast-pair/specifications/extensions/batterynotification
