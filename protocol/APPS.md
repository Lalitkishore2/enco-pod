# Android companion app research for build 13

Enco Pod uses its own implementation. This is a reproducible index of interoperability evidence. No third-party APKs, artwork, decompiled code or device recordings are bundled.

## Direct inspection of three Android releases

REA and JADX were used for static inspection of these public release files. Each SHA-256 matched the downloaded APK. Android signature verification checks package integrity. It does not establish device compatibility. The class and method observations below are limited to these versions. None of the three packages was run against a physical headset.

### [QuickBuds 7.1.1](https://github.com/spizganed/QuickBuds/releases/tag/v7.1.1)

- Package `com.spizganed.quickbuds`
- APK SHA-256 `d4e50a4d2b730ef9c780f6ce2def929574465c297e55fd7ac32f62d863170d8f`
- REA package record `ev_fbaaa7df85dc14250a00df7a587f9f2d4b819c8c3852d7c565997c4685a79efd`
- `com.spizganed.quickbuds.bluetooth.BudsConnectionManager.connect` The connection manager checks for a connection already in progress. Enco Pod allows one settings check at a time. REA `ev_5908e74bae9a5f973b942aa16826021b1ca4fb899dbb3c24e8c662d1262eb674`
- `com.spizganed.quickbuds.bluetooth.BudsConnectionManager.sendAnc` The Android method dispatches a named mode. The actual wire values require separate protocol evidence. REA `ev_a5f08365e8e67323c05fd984997d3a9f8df96b0d6f1bee7f001b3cb90219c8cb`

### [PairFree 0.45.0](https://github.com/Omega-Destroyer/PairFree/releases/tag/v0.45.0)

- Package `io.github.omegadestroyer.pairfree`
- APK SHA-256 `d2b8757a7f81ed02383a82ce3dfa4edd55af14981176b861a0c5d82786c73015`
- REA package record `ev_55fdde434ff06b2f274a5a4e71a7212c4567e432a466dcfb7a6d02cf909c555a`
- `io.github.omegadestroyer.pairfree.tile.NoiseTileService.onClick` A quick settings tile handles a noise action. Obfuscation limits the trace. This is UI evidence only. REA `ev_d26c4e3256f3b478889b78a7ee07d6c6781815ba1b0f17ff8a2e49c1cb83404c`

### [realbuds-oss 0.1.1](https://github.com/rafsanbasunia/realbuds-oss/releases/tag/v0.1.1)

- Package `com.realbuds.app`
- APK SHA-256 `7d9deb94b48a11adca024812e933d0f12c6c2f325287bf5a42174014fbf176fc`
- REA package record `ev_25ce11f4564c6a340bfc2791c7eda8d4e985aa19ed8ed1cfebea4ec47545b190`
- `com.realbuds.app.proto.Protocol.responseOf` Response IDs set bit 15 of a command. The existing OPPO transport also checks the transaction number. Sharing a convention does not qualify a realme model. REA `ev_372e2012fe8fcae73bee29e1a2c8611cb018be23a6b6211514870771222db9b9`

## Coverage of public documentation

Scanned all 43 comparison guides and 44 protocol documents in the [pinned PairFree reference](https://github.com/Omega-Destroyer/PairFree/tree/67877f47ebce79ce2893799384f36ee48eb0e36e/docs). The columns link to the source for each family. Transport terms are a text search for RFCOMM or SPP and GATT or BLE. A mention may describe an alternative or an unsupported device. These counts cover public documents, not tested apps or supported brands.

See [Android controls](COMPATIBILITY.md#android-hardware-controls) for supported settings and test limits. Shared tools include phone EQ, balance, profile preferences and media controls. Hardware checks are opt-in and model-specific. We did not inspect account sessions, collect private traffic, access firmware or try to unlock restricted services.

| Family | Comparison | Protocol | Transport terms | Enco Pod Android |
| --- | --- | --- | --- | --- |
| 1MORE | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/1more.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/1more/PROTOCOL.md) | Classic | Shared tools |
| Apple / Beats | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/airpods-beats.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apple/PROTOCOL.md) | LE | Shared tools |
| Audio-Technica | - | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/audiotechnica/PROTOCOL.md) | Classic, LE | Shared tools |
| Baseus | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/baseus.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/baseus/PROTOCOL.md) | Classic, LE | Shared tools |
| Beyerdynamic | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/beyerdynamic.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/beyerdynamic/PROTOCOL.md) | Classic, LE | Shared tools |
| boAt | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/boat.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/boat/PROTOCOL.md) | Classic, LE | Shared tools |
| Bose | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/bose.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/bose/PROTOCOL.md) | Classic | Selected models |
| Cambridge | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/cambridge.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/cambridge/PROTOCOL.md) | Classic, LE | Shared tools |
| Dell | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/dell.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/dell/PROTOCOL.md) | Classic, LE | Shared tools |
| Denon | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/denon.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/denon/PROTOCOL.md) | Classic, LE | Shared tools |
| Earfun | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/earfun.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/earfun/PROTOCOL.md) | Classic | Shared tools |
| Edifier | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/edifier.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/edifier/PROTOCOL.md) | Classic, LE | Shared tools |
| EPOS | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/epos.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/epos/PROTOCOL.md) | Classic | Shared tools |
| Fairbuds | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/fairbuds.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/fairbuds/PROTOCOL.md) | Classic, LE | Shared tools |
| GoBoult | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/goboult.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/goboult/PROTOCOL.md) | LE | Shared tools |
| Hoco | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/hoco.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/hoco/PROTOCOL.md) | LE | Shared tools |
| Honor | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/honor.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/honor/PROTOCOL.md) | Classic | Shared tools |
| Huawei | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/huawei.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/huawei/PROTOCOL.md) | Classic | Selected models |
| Jabra | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/jabra.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/jabra/PROTOCOL.md) | Classic, LE | Shared tools |
| JBL | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/jbl.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/jbl/PROTOCOL.md) | Classic, LE | Shared tools |
| KZ | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/kz.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/kz/PROTOCOL.md) | Classic, LE | Shared tools |
| Lenovo | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/lenovo.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/lenovo/PROTOCOL.md) | Classic, LE | Shared tools |
| Moondrop | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/moondrop.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/moondrop/PROTOCOL.md) | Classic, LE | Shared tools |
| Motorola | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/motorola.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/motorola/PROTOCOL.md) | Classic, LE | Shared tools |
| Nothing / CMF | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/nothing.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/nothing/PROTOCOL.md) | Classic | Selected models |
| OnePlus / OPPO | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/oneplus.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/oneplus/PROTOCOL.md) | Classic, LE | Selected models |
| Philips | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/philips.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/philips/PROTOCOL.md) | Classic, LE | Shared tools |
| Pixel Buds | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/pixel-buds.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/pixel/PROTOCOL.md) | Classic, LE | Shared tools |
| QCY | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/qcy.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/qcy/PROTOCOL.md) | Classic, LE | Shared tools |
| Samsung Galaxy | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/galaxy-buds.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/samsung/PROTOCOL.md) | Classic | Selected models |
| Sennheiser | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/sennheiser.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/sennheiser/PROTOCOL.md) | Classic, LE | Shared tools |
| Shokz | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/shokz.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/shokz/PROTOCOL.md) | Classic | Shared tools |
| Skullcandy | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/skullcandy.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/skullcandy/PROTOCOL.md) | Classic, LE | Selected models |
| Sony | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/sony.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/sony/PROTOCOL.md) | Classic, LE | Selected models |
| Soundcore | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/soundcore.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/soundcore/PROTOCOL.md) | Classic, LE | Shared tools |
| SoundPEATS | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/soundpeats.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/soundpeats/PROTOCOL.md) | Classic, LE | Shared tools |
| Technics | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/technics.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/technics/PROTOCOL.md) | Classic, LE | Shared tools |
| Teufel | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/teufel.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/teufel/PROTOCOL.md) | Classic | Shared tools |
| TOZO | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/tozo.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/tozo/PROTOCOL.md) | LE | Shared tools |
| Ugreen | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/ugreen.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/ugreen/PROTOCOL.md) | Classic, LE | Shared tools |
| vivo | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/vivo.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/vivo/PROTOCOL.md) | Classic, LE | Shared tools |
| Walkers | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/walkers.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/walkers/PROTOCOL.md) | Classic, LE | Shared tools |
| Xiaomi | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/xiaomi.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/xiaomi/PROTOCOL.md) | Classic, LE | Shared tools |
| Yandex | [Guide](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/apps/yandex.md) | [Notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/yandex/PROTOCOL.md) | LE | Shared tools |

## Independent checks

- Read-only Bluetooth requests to one physical Sesh ANC verified noise and Game mode responses, the AB1562 chip family, four preset groups and a current group. The app recognizes existing groups. The display names are based on the [documented model mapping](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/skullcandy/PROTOCOL.md). Changes were exercised only with a simulator.
- [GalaxyBudsClient status recordings](https://github.com/ThePBone/GalaxyBudsClient/tree/b5906c4f0346f74a0c8ba65056c89c5225ae1d62/GalaxyBudsClient.Tests/TestData/ExtendedStatusUpdate) were replayed locally for eight models. The decoder returned both earbud levels and the expected number of settings for every sample. See the [Samsung protocol notes](https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/docs/SAMSUNG-PROTOCOL.md).
- [LibreBuds](https://github.com/librebuds/librebuds/tree/0aa3ef05c72633eb56c6f5d9a3c65abda05c6604/test-vectors/round1) supplied an independent reference for Huawei battery and noise frames.
- [Packet tests](../android/app/src/test/java/dev/encopod/MultiBrandTest.kt) use short protocol examples and synthetic device responses. [Verification](../VERIFICATION.md) describes the Android runs. No claim of universal hardware control follows from a successful simulation.
