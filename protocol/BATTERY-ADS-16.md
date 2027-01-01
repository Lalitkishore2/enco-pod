# Passive battery reports on Android

**A 15-byte Fast Pair body can contain a battery report or none at all.** These findings come from specifications and source code. Examples are synthetic. No hardware was tested.

## Which reading belongs to the selected output?

Use a short, user-initiated scan. [Android](https://developer.android.com/reference/android/bluetooth/le/ScanResult#getDevice()) can return a recognized bond's original address. Supplement [connected readings](BATTERY-FIND.md) only on an exact match to the currently selected bonded device. A Classic audio connection alone cannot identify a separate LE advertiser.

Otherwise let the user explicitly choose a **nearby, unverified** reading for this session. Never auto-assign by name, model, strongest signal, timing or a lone result. [Addresses can rotate](https://developers.google.com/nearby/fast-pair/specifications/configuration#BleAddress). Expire stale readings, clear on selection change and never join different advertisers or retain raw packets. Leave missing components blank.

## Byte boundaries

Offsets start at zero and are decimal. Bytes and masks are hexadecimal. [ScanRecord](https://developer.android.com/reference/android/bluetooth/le/ScanRecord) strips the UUID from service data and the company ID from manufacturer data. In raw bytes, walk complete length-prefixed elements. For the examples below, skip `12 16 2C FE` or `1E FF 4C 00` including the length. Preserve element boundaries when IDs repeat. [Android 9](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-9.0.0_r1/core/java/android/bluetooth/le/ScanRecord.java#239) overwrites duplicate manufacturer entries and [Android 16](https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/tags/android-16.0.0_r1/framework/java/android/bluetooth/le/ScanRecord.java#625) concatenates them. Discard truncated results.

## Google Fast Pair · 0xFE2C

The ordinary three-byte [pairing model ID](https://developers.google.com/nearby/fast-pair/specifications/service/provider#AdvertisingWhenDiscoverable) carries no levels. The [account advertisement](https://developers.google.com/nearby/fast-pair/specifications/service/provider#AccountData) below carries no model name or ID.

1. Standard byte 0 is `00`. From offset 1 [walk field headers](https://github.com/google/nearby/blob/af790d0103ef64a77d47e152aa3dc453d8c8463e/fastpair/dataparser/fast_pair_data_parser.cc#L147-L163). The high nibble counts following bytes and the low nibble gives the type. Advance by one plus length. Reject overruns, duplicate battery fields and unsupported layouts. Never search inside values.
2. Validate and skip the variable filter (type `0` or `2`, show or hide pairing UI) and salt (`21`, two bytes). [Older Google tests](https://github.com/google/nearby/blob/af790d0103ef64a77d47e152aa3dc453d8c8463e/fastpair/dataparser/fast_pair_data_parser_test.cc#L573-L599) also use a one-byte salt (`11`). In [Audio switch](https://developers.google.com/nearby/fast-pair/specifications/extensions/sass#SassRandomResolvableAdvertisement) byte 0 is `10`. Skip the opaque type `6` field following any optional public battery data.
3. [Battery notification](https://developers.google.com/nearby/fast-pair/specifications/extensions/batterynotification) headers `33` (show) and `34` (hide) both carry **left, right, case**. [Google's decoder](https://github.com/google/nearby/blob/af790d0103ef64a77d47e152aa3dc453d8c8463e/fastpair/common/battery_notification.cc#L33-L82) also accepts `13` or `14` for one unlabeled level. Bit 7 (mask `80`) means charging. Mask with `7F` for 0–100%, including zero. `7F` and `FF` mean unknown level. Treat masked values 101–126 as invalid for that component alone.

| 15 bytes after the UUID | Result |
| --- | --- |
| `00 62 12 34 56 78 9A BC 21 DE AD 33 E4 00 7F` | Filter at 2–7, salt at 9–10, header at 11. Bytes 12–14 give left 100% charging, right 0%, case unknown. |
| `00 A2 12 34 56 78 9A BC DE F0 11 33 21 32 46` | The filter occupies 2–11. Its final `33` is data. Only salt follows, so no battery reading. |

## Apple AirPods · company 0x004C

Use only a complete [27-byte status record](https://github.com/d4rken-org/capod/blob/60e560366443eb527559e85c80b90653d71e7bcc/app/src/main/java/eu/darken/capod/pods/core/apple/ble/protocol/ProximityPairing.kt#L60-L67) starting `07 19 01` (type, 25-byte payload length, prefix). Ignore other variants and bytes 8–26. [Apple lists product names](https://support.apple.com/en-us/109525). The wire codes and offsets below are open-source observations, separate from Apple's printed model numbers.

| Exact bytes 3–4 in transmission order | Model in the same order |
| --- | --- |
| `02 20`, `0F 20`, `13 20`, `19 20`, `1B 20` | [AirPods 1, 2, 3, 4, 4 ANC](https://github.com/librepods-org/librepods/blob/89356c08cea3db0b6b54792d9329d09a87cc85fa/android/app/src/main/java/me/kavishdevar/librepods/bluetooth/BLEManager.kt#L89-L98) |
| `36 20`, `30 20` | [AirPods 5](https://github.com/d4rken-org/capod/blob/60e560366443eb527559e85c80b90653d71e7bcc/app/src/main/java/eu/darken/capod/pods/core/apple/ble/devices/airpods/AirPodsGen5.kt#L92), [5 with wireless case](https://github.com/d4rken-org/capod/blob/60e560366443eb527559e85c80b90653d71e7bcc/app/src/main/java/eu/darken/capod/pods/core/apple/ble/devices/airpods/AirPodsGen5Wireless.kt#L92) |
| `0E 20`, `14 20`, `24 20`, `27 20` | [AirPods Pro 1, 2 Lightning, 2 USB-C, 3](https://github.com/adolfintel/OpenPods/blob/9cd800875f594fa6eb7325dd33d9216c476a5782/app/src/main/java/com/dosse/airpods/pods/PodsStatus.java#L72-L87) |
| `0A 20`, `1F 20`, `2D 20` | [AirPods Max 1 Lightning, 1 USB-C](https://github.com/librepods-org/librepods/blob/89356c08cea3db0b6b54792d9329d09a87cc85fa/android/app/src/main/java/me/kavishdevar/librepods/bluetooth/BLEManager.kt#L97-L98), [Max 2](https://github.com/d4rken-org/capod/blob/60e560366443eb527559e85c80b90653d71e7bcc/app/src/main/java/eu/darken/capod/pods/core/apple/ble/devices/airpods/AirPodsMax2.kt#L92) |

For earbuds, [LibrePods](https://github.com/librepods-org/librepods/blob/89356c08cea3db0b6b54792d9329d09a87cc85fa/android/app/src/main/java/me/kavishdevar/librepods/bluetooth/BLEManager.kt#L433-L462) and [OpenPods](https://github.com/adolfintel/OpenPods/blob/9cd800875f594fa6eb7325dd33d9216c476a5782/app/src/main/java/com/dosse/airpods/pods/PodsStatus.java#L48-L60) swap **both** battery and charging assignments per packet.

| Byte 5 mask `20` | Byte 6 low nibble + byte 7 mask `10` | Byte 6 high nibble + byte 7 mask `20` |
| --- | --- | --- |
| Set | Left | Right |
| Clear | Right | Left |

The low nibble of byte 7 gives the case level. Mask `40` means the case is charging. For [Max](https://github.com/d4rken-org/capod/blob/60e560366443eb527559e85c80b90653d71e7bcc/app/src/main/java/eu/darken/capod/pods/core/apple/ble/devices/SingleApplePods.kt#L13-L27) use only byte 6 low nibble and [byte 7 mask `10`](https://github.com/d4rken-org/capod/blob/60e560366443eb527559e85c80b90653d71e7bcc/app/src/main/java/eu/darken/capod/pods/core/apple/ble/devices/airpods/AirPodsMax2.kt#L32-L44). Skip unknown models.

Display `0`–`A` as approximate 10% steps. `F` means unavailable. Leave `B`–`E` unknown because [OpenPods hides them](https://github.com/adolfintel/OpenPods/blob/9cd800875f594fa6eb7325dd33d9216c476a5782/app/src/main/java/com/dosse/airpods/pods/Pod.java#L26-L43) and [CAPod caps them at 100%](https://github.com/d4rken-org/capod/blob/60e560366443eb527559e85c80b90653d71e7bcc/app/src/main/java/eu/darken/capod/pods/core/apple/ble/devices/DualApplePods.kt#L35-L47). To [check both orientations](https://github.com/d4rken-org/capod/blob/60e560366443eb527559e85c80b90653d71e7bcc/app/src/test/java/eu/darken/capod/pods/core/apple/ble/devices/airpods/AirPodsGen5WirelessTest.kt#L55-L126), try `20 83 15` and `00 38 25` at offsets 5–7. Both give left ≈30% charging, right ≈80%, case ≈50%.
