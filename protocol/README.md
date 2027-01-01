# Enco Buds3 Pro+ control link

See [Android playback, signal and updates](ANDROID-SIGNAL-EQ-UPDATES.md) for the difference between a confirmed saved slot and a measured change in audio.

This page describes the OPPO profile. Enco Pod 1.4 also supports paired Bluetooth audio devices through standard OS controls. For other models the app leaves this channel closed. See [device support and EQ paths](COMPATIBILITY.md) for the evidence, limits and playback checks.

## First check on your own pair

1. Start with the Poco. Connect **OPPO Enco Buds3 Pro+** for media in Bluetooth settings. Leave the case open with the buds out. Close HeyMelody and the PC companion during this first check so that only one controller is using Bluetooth.
2. In Enco Pod, allow Nearby devices and select your paired earbuds. Wait a few seconds. Check the left and right levels. A missing case reading is possible even when phone audio works. Put one bud in the open case and tap **Refresh readings**. The app leaves unreported levels blank.
3. Try **ANC**, **Off** and **Transparency** in a quiet place. Listen for the actual change and check that the chosen mode survives a refresh. Then use the earbud hold gesture and see whether the app follows. Do the same with each sound preset. Switch back to your original settings.
4. Try Game mode with one game and check the value after two seconds. Try one touch change at a time and verify it with the gesture. To try dual connection, enable it first, then connect from Windows Bluetooth settings. Switching off dual connection may drop one connection.
5. Test Find only with **both buds out of your ears** and clear of anyone else. The documented command rings both together. Keep them connected, stop the chime and wait for silence before wearing them. A dropped connection can prevent a stop command from arriving.
6. Repeat the battery and noise checks on the PC, with the other controller closed. If both work separately but only one works during dual connection, the headset may support a single controller alongside two media connections. Use the app on the device where the control link works.

If controls do not appear, verify media playback, close competing controllers and reconnect. A Bluetooth audio connection by itself does not prove a working control channel. Record the app version, model, firmware, operating system, which controls appear, and what a refresh shows. Keep Bluetooth addresses, location and paired device names private. Do not try another model's command table.

## Evidence and limits

| ID | Evidence | Scope |
| --- | --- | --- |
| P1 | Windows Plug and Play on this PC lists the paired **OPPO Enco Buds3 Pro+** and the service UUID below. Its cached service label reads **OPPO Enco Air4 Pro**. | The shared service label is insufficient for model identification. The primary paired name is the model check. |
| P2 | Connected pair via Windows Bluetooth Classic, product 06A010 and firmware 110.110.100. | The Android lab session read both earbuds, case, EQ, noise, feature flags, ten gesture rows, two connected peers and an empty custom EQ list. It confirmed and restored three changes. See [results](../VERIFICATION.md). |
| P3 | [OPPO India product page](https://www.oppo.com/in/accessories/enco-buds3-pro-plus/) | ANC, transparency, three built-in EQ presets, touch controls, low latency and dual connection. The 47 ms result uses OPPO phones in lab conditions. Alive Audio depends on selected OPPO or OnePlus phones, and the camera gesture depends on ColorOS. |
| P4 | [QuickBuds model catalog, entry 06A010](https://github.com/spizganed/QuickBuds/blob/4c593a31a89005b0e9c334776f374cc2390a06bc/app/src/main/assets/models.json) and [EQ name mapping](https://github.com/spizganed/QuickBuds/blob/4c593a31a89005b0e9c334776f374cc2390a06bc/app/src/main/kotlin/com/spizganed/quickbuds/widget/EqPresets.kt) | Specific Pro+ mode slots, query list, touch masks and EQ slot order. OPPO markets slot 0 as Original Sound. The non-plus **06A850** has a different profile. |
| P5 | [QuickBuds interoperability notes](https://github.com/spizganed/QuickBuds/blob/4c593a31a89005b0e9c334776f374cc2390a06bc/docs/OPPO-PROTOCOL.md), sections 1–10, 13–19 and 21. [OppoPods protocol notes](https://github.com/Leaf-lsgtky/OppoPods/blob/master/docs/HeyMelody_Bluetooth_Protocol_Notes.md) | Family-level evidence for framing, push notifications, queries and setting encodings. Reports on related models cannot verify the Pro+ in hand. |
| P6 | [ProtocolTest.kt](../android/app/src/test/java/dev/encopod/ProtocolTest.kt) | Recorded, anonymized and synthetic byte-level inputs and expected results for the Kotlin implementation. These tests exercise the parser and output encoder without Bluetooth hardware. |
| P7 | Enco Pod 1.3 direct Windows RFCOMM session on product 06A010, firmware 110.110.100 | The current list had three occupied slots with IDs 7, 8 and 9. A second connection confirmed the replacement in slot 8 and selection of the unchanged slot 9. |

Both platforms support offline curve editing. Hardware changes require the custom EQ capability and a valid preset list. The list was empty in early testing and filled in the 1.3 session. Hardware tests covered editing and reselecting an existing preset. Creating a new slot was tested with a simulator. There is no verified delete operation. The app makes no assumption about in-ear sensing, head tracking, individual Find channels, case speakers or a spatial audio mode on the Poco. The multipoint list is read-only and firmware updates stay with the manufacturer.

## Implementation notes

The Android implementation lives in [Protocol.kt](../android/app/src/main/java/dev/encopod/Protocol.kt). Windows uses [protocol.py](../windows/protocol.py). Each creates fresh state per link. Code uses only the Bluetooth Classic RFCOMM service `0000079a-d102-11e1-9b23-00025b00a5a5` and lets the OS resolve the channel. Neither component opens BESOTA. Both apps can use an exact bonded name match when the optional product query is silent. An explicit contradictory ID disables settings for the session.

For a whole frame, send `AA`, an unsigned LEB128 count of the remaining bytes, two zero bytes, command (little-endian 16 bits), sequence (8 bits), payload length (little-endian 16 bits), then the payload. Some large replies arrive in numbered slices. Replies set bit 15 on a command and ordinarily begin with status 00 on success. A write acknowledgement does not supply the new value. Android verifies the subsequent read request's sequence and reported value. A push can refresh a display independently.

All numbers in the following table are hexadecimal except bitmap bit positions. The bitmap follows the status in the `8100` response, least significant bit first.

| Function | Request | Evidence required to offer a control | Setting |
| --- | --- | --- | --- |
| Profile | `0100`, `0103`, `0105` | Product `10 A0 06` in little-endian order if supplied. Bit 0 for firmware. | Read only |
| Battery | `0106` | Count and pairs of part and level. Parts 1, 2 and 3 mean left, right and case. Bit 7 indicates charging. | Read only |
| Updates | `0200` | Subscribe only to offered battery, noise, game and peer-list codes | `0205` with count and codes if bit 22, otherwise `0201` per code |
| Noise | `010C 01 01` | Bit 8 and recognized mask | `0404 01 01` plus 01 ANC, 02 Off or 04 Transparency |
| Hold cycle | `010C 02 01` | Bit 8 and shared hold mask | `0404 02 01` plus the union of applicable noise bits |
| Game, dual | `010D 05 05 0B 11 06 1B` | Bit 7 and a boolean value for each respective key | `0403` plus 06 for game or 11 for dual, then 00 or 01 |
| Built-in EQ | `010F` | Bit 10 and preset ID | `0406` with 00 Original Sound, 01 Bass Boost or 02 Clear Vocals |
| Custom EQ | `0122` | Bit 34 and complete list, possibly empty | `0418` with 01 create or 02 save, gain range, ID, named frequency and gain data |
| Touch | `0108` | Bit 3 and complete rows of side, button, action, function | `0401` with full count and preserved rows, modifying one eligible function |
| Connected hosts | `0112` | Bit 29 and valid names with connection state 02 | Read only |
| Find | No separate mode query | Bit 5. Audible response cannot be established by software alone. | `0400 01` start both, `0400 00` stop |

### Custom EQ on the Pro+

The value in the slot field is an ID, not an array index. The observed range across implementations is 3 through 9. Only IDs actually in the latest list may be edited. Three records can share the name “My EQ”. The apps preserve that name when selecting a record, display its slot and derive an extra label from the six gains when possible.

An existing slot uses action 02 within command `0418`. For the authorized test, the acknowledgement for the Cinema edit was `00 08`. A fresh `810F` answer reported slot 8 and `8122` marked that record selected. The same procedure with the unchanged Detail record returned `00 09` and both readers reported slot 9 active. A write acknowledgement alone is insufficient. In 1.4 both edits and selections need a fresh full profile match, the selected flag in the list and the same ID in the active-EQ reply. These fields confirm what the device reports. They do not measure acoustic output. Reject stale edits if another controller has replaced the source slot.

### Example frames

These are constructed test vectors for offline parser checks. They are not recordings from this pair.

```text
AA 07 00 00 00 01 01 00 00                          capability request
AA 0B 00 00 03 81 02 04 00 00 10 A0 06              expected product ID
AA 0F 00 00 06 81 F0 08 00 00 03 01 E4 02 46 03 32 left 100% charging, right 70%, case 50%
AA 0B 00 00 04 02 00 04 00 01 01 02 3C              right level update to 60%
AA 0B 00 00 0C 81 06 04 00 00 01 01 04              transparency report
```
