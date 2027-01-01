# Android settings in build 19

Android and the website read the same [model list](../../android/app/src/main/assets/models.tsv). It includes commercial names and Bluetooth aliases. The search index never selects a wire protocol. An alias can show a guide, while only the actual paired name, active media route, service and replies allow a hardware control. An unlisted or renamed device can still use the phone tools.

## Sony

[Sony's compatibility list](https://www.sony.com/electronics/support/wireless-headphones-bluetooth-headphones/wh-1000xm4/articles/00346846) includes WH-CH520, WH-CH530, WH-CH730N, WH-H900N, WH-H910N, WH-XB700, WH-XB900N and WH-XB910N. The Android adapter now checks for Sony's existing MDR services on these models. The manufacturer list alone establishes no specific setting.

The [EQ protocol notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/sony/PROTOCOL.md) and [WH-1000XM4 recording](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/sony/reports/WH-1000XM4_3.0.1.txt) describe factory preset selection. Check the negotiated function table, parse the returned preset IDs and read the current selection. Only recognized factory IDs present in the response are selectable. Send a single ID with zero band values, then query the selection again. A custom curve stays untouched. Unsupported layouts are omitted. Noise modes and EQ are discovered independently.

## boAt

[boAt's protocol notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/boat/PROTOCOL.md) and [model transport table](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/data/boat/commands.json) identify four Bluetrum models in the directory. Airdopes ProClip can check dual connection. Airdopes Prime 702 ANC, Nirvana Eutopia 2 ANC and [Rockerz Plus 450 ANC](https://www.boat-lifestyle.com/products/boat-rockerz-plus-450-anc) can additionally check noise control and spatial audio.

The app requires an ordered information response with matching sequence, firmware and a valid battery report. Each control needs its own valid field. A change rereads the current setting before sending one command. A new information response must confirm the result. Missing fields, a changed firmware identifier, malformed fragments and unrelated notifications cannot confirm a change.

[Rockerz 518](https://support.boat-lifestyle.com/articles/rockerz-wireless/rockerz-518/621d0b562b115f64864d7eec) uses the phone tools and headphone buttons. Other Rockerz models do not inherit a protocol from the family name.

The new exchanges are experimental. The [tests](../../android/app/src/test/java/dev/encopod/HeadphoneSettingsTest.kt) exercise simulated replies. Real firmware, response timing and audible effects can differ.
