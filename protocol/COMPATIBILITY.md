# Bluetooth compatibility and EQ verification

This review covers Enco Pod (`dev.encopod`) on Android and Windows. [Verification notes](../VERIFICATION.md) distinguish simulated Bluetooth checks from physical device results.

## Android device profiles

The selected Bluetooth address owns its phone EQ, A/B history, custom curve draft, balance, effect preferences, app rules, personalized volume, volume ceiling, disconnect pause, break interval and sleep timer duration. The active timer ends on disconnect. Saved curves remain reusable across devices. Switching profiles does not change Android’s output selection. The effect and volume watcher check the route and audio mode again before applying the profile.

### Android hardware controls

In **Buds**, choose the paired headset Android uses for media. End any call. Build 18 checks for settings automatically on supported models. Battery-only profiles skip the settings panel. If necessary, close the manufacturer's app so it releases its Bluetooth connection and use **Read earbud settings** or **Refresh earbud settings**. A service lookup, several battery sources and a settings read can take a few seconds each.

| Family and example names | What the beta can read or change | Extra checks |
| --- | --- | --- |
| realme Buds Air, T, N, Wireless and TechLife selections | Battery and model-specific noise, factory EQ, Game mode, dual connection, wear detection, wind reduction and 3D audio | Feature flags and product ID. T300 can use its observed feature signature with a live battery reply |
| soundcore including Space A40, Liberty, P, Space and Q models | Battery steps, firmware, noise control, Game mode, dual connection, wear detection and touch tones by layout | Matching serial service, model prefix, firmware format and field lengths. Some controls depend on codec and firmware |
| HONOR Earbuds, CHOICE and selected aliases | Battery, noise modes, strength, EQ presets and selected detection, hold-cycle or Game controls | Per-model mode codes, valid tags, preset lists and checksums |
| EarFun Air Pro 4, 4i, Air 2 NC, Air Life, OpenJump, Clip, Clip 2, Wave Life, Tune Pro, Wave Pro 2 | Battery and selected noise, Game, spatial, bass, timer, prompt, touch and wear controls | Two frame families. Writes require a live battery report and matching status |
| Skullcandy Sesh ANC, Sesh ANC Active, Push ANC Active | Reported battery levels (beta), noise, Game mode and an existing earbud EQ preset | Airoha service, module replies, known chip and preset table for EQ |
| Samsung Galaxy Buds, Buds+, Live, Pro, Buds2, FE, Core and selected Buds3 and Buds4 models | Earbud levels, case on newer models, ambient sound or noise control, preset EQ and Game mode where present | Basic status can supply battery alone. Settings require extended status with a valid checksum and model-specific offsets |
| boAt Nirvana Crystl, Ion, Ion ANC, Ion ANC Pro, Iris, Rockerz 150 Pro, 255 ANC, Trinity Gen 2 and Trinity Grande | Battery plus a model-specific subset of ANC, ambient, in-ear detection, dual connection and spatial audio | WuQi service, valid battery response, checksum, supported status and matching readback |
| boAt Airdopes Flex 454 ANC, Nirvana 525ANC, Lucid, Space, Rockerz 255 Pro+, 330 Pro, 333 and 333 Pro | Primary bud or headset level and, when available on true wireless pairs, case battery | Airoha protocol and matching component replies. Rockerz 518 keeps phone controls |
| AirPods and Noise | Phone tools. Approximate AirPods battery on a manual scan and links to Noise Audio on supported Master Buds | No proprietary settings writes. A private address can belong to another person |
| OnePlus Nord Buds 3r | Battery, Balanced / Bass / Serenade EQ, Game mode, dual connection and 3D audio | No ANC or wear controls. A single awake earbud can report its level |
| OnePlus Nord Buds 4 | Battery, Balanced / Serenade / Bass Mode EQ, noise control, Game mode, dual connection, wear detection, 3D audio and BassWave | Independent status checks. Phone and player support affect the 3D effect |
| Other OnePlus Buds 3 / 4, Nord Buds and selected OPPO Enco models | Battery, noise, factory EQ, Game mode, wear detection and dual connection according to model | [Model checks and fallback](BATTERY-FIND.md#settings-in-build-18), capability bits, valid live state, matching command and sequence |
| Nothing Ear and CMF Buds families with checksummed replies | Battery, noise strength and transparency, Game mode and wear detection | Product ID, frame sequence, response code and checksum |
| Huawei FreeBuds, FreeLace Pro 2, FreeClip and FreeArc selections | Battery, plus noise control on models that report the two-byte mode | Packet integrity and tag lengths. Legacy one-byte noise commands are excluded |
| boAt Rockerz Plus 450 ANC, Nirvana Eutopia 2 ANC, Airdopes Prime 702 ANC and Airdopes ProClip | Battery, dual connection and, except for ProClip, noise control and spatial audio | Matching [Bluetrum information response](research/SETTINGS-19.md), firmware, battery and per-field validation. A fresh query checks any change |
| Sony WF / WH, LinkBuds and selected WI models | Device or component battery, noise control, [Sony factory EQ](research/SETTINGS-19.md) | Negotiated protocol version, advertised functions and valid state. EQ selection uses only reported factory IDs |
| Bose QuietComfort, SoundSport and selected other headphones | Battery, tone bands within reported ranges, automatic play/pause, auto answer and QC35 noise control | Reported product and successful status for each function |

[Look up a model](https://lalitkishore2.github.io/enco-pod/#models) or see the [headphone checks](research/SETTINGS-19.md) and [earbud checks](research/SETTINGS-18.md). These are candidates for a live check. A Bluetooth name alone cannot confirm a model. Use only your own known devices. Speakers, unknown models, unrecognized settings and devices without an advertised compatible service keep the shared phone tools. For example, the Bose SoundLink Mini II speaker does not use the QuietComfort profile. LE Audio alone does not provide the required serial service.

Each change opens a new connection, reads the existing value, checks the current audio route and sends at most one setting change. Only a matching returned value counts as confirmation. If a request times out, the state may have changed on the hardware. Check before trying again. The app drops the hardware readings when you leave the screen. There is no automatic write on connect.

The existing [OPPO Enco Buds3 Pro+](README.md) integration is separate. An onboard preset changes the headset. Phone EQ processes compatible Android playback and can be combined with it. Turn off phone EQ while comparing onboard presets to hear them in isolation.

See the [app and protocol evidence](APPS.md) and [test results](../VERIFICATION.md). Availability depends on the exact model, firmware and connection. Other operating systems do not inherit these Android profiles.

### Skullcandy beta

Android checks battery and settings automatically on Sesh ANC, Sesh ANC Active and Push ANC Active. The check requires an audio device with a matching Bluetooth name, a bond, the selected media route and the Airoha serial service. An Android alias alone cannot enable it. Bluetooth names and service identifiers do not authenticate a model. Use only with your own known earbuds.

The app checks noise and low-latency modes independently. On known chip layouts it reads the audio path and preset table, then the active group. A Sesh ANC with the expected three groups offers Music, Podcast and Movie. On the two Active models the third preset is Bass boost. A recognized fourth custom group can be recalled. Enco Pod never writes the filter coefficients or replaces stored presets on these models.

[Skullcandy’s Sesh ANC guide](https://www.skullcandy.com/blogs/product-help/sesh-anc) describes the modes and physical button behavior. The [Airoha protocol notes](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/skullcandy/PROTOCOL.md) document the mode encodings and EQ categories. [RACE framing](https://github.com/Omega-Destroyer/PairFree/blob/67877f47ebce79ce2893799384f36ee48eb0e36e/docs/jbl/PROTOCOL.md) describes the module response layout. One physical Sesh ANC answered read-only checks over Bluetooth from Windows. Hardware writes and the two Active models still need physical testing.

## What a generic pair can expose

Track **paired**, **profile connected** and **routed** separately. [Device class][class] is a hint. Reserve OPPO RFCOMM, ANC, gestures, onboard EQ, game mode, multipoint settings and the native Find chime for [verified models and capabilities](README.md).

| Feature | Android 15 | Windows |
| --- | --- | --- |
| Choose a pair | Request [`BLUETOOTH_CONNECT`][perm] for [bonded devices and profile proxies][adapter], `BLUETOOTH_SCAN` for discovery. Check [A2DP streaming][a2dp], [SCO call audio][hfp] and [LE Audio groups][le] separately. | [BluetoothFindFirstDevice][find] covers Classic only. Include active [render endpoints][enum] for LE audio. Use endpoint IDs and [container identity][container] where available. Never auto-select by ambiguous name. |
| Playback | Match the selected device or LE group to an [A2DP or BLE headset output][type]. [AudioManager][am] predicts the route for media attributes, changes media volume unless fixed and dispatches media keys to the current consumer. Pause automatic actions on ambiguous routes or calls. | Check [default role and direction][default] before changing [endpoint volume][volume]. [Pause][pause] is a player request. Windows 11 [unifies Classic outputs][classic] and may switch to HFP when the headset mic opens or a communications stream starts. |
| Battery | No public API 35 [BluetoothDevice][device] battery getter. See [battery sources and Find sound](BATTERY-FIND.md) for Android system reports, [GATT][agatt] and model-specific data. | [HFP indicators][wbatt] may supply a [cached reading](../windows/winlink.py). [WinRT GATT][wgatt] is another optional source. |

For [Battery Service][bas] read [`180F` / `2A19`][ids] as 0–100%. Show one unlabeled reading as **Device**. Identify multiple instances by their descriptors. Leave unknown sides, case and charging blank. Never infer them from ordering.

## Reduce Android EQ bypass

1. Attach [DynamicsProcessing][dp] to positive IDs from cooperating players' [AudioEffect OPEN/CLOSE][fx] events. Validate [external broadcasts][receiver], deduplicate and release on close, route loss or disable. Distinguish missing events from [PlayerReceiver](../android/app/src/main/java/dev/encopod/PlayerReceiver.kt) rejecting an [unresolvable package][uid]. Players can omit events and [Android 15's MusicFxHelper][helper] targets its forwarded copy to one package.
2. [Public playback callbacks][monitor] [strip session and device IDs][redact]. Foreground app detection cannot supply them. [Playback capture][cap] copies permitted audio with consent and cannot replace the original stream.
3. Keep [PlayerEq](../android/app/src/main/java/dev/encopod/PlayerEq.kt)'s deprecated session-zero fallback mutually exclusive with player effects. [Android 15 AudioFlinger][suspend] can suspend global effects when another session enables one, [rejects direct output effects][direct] and handles offload separately. Disable competing EQ and test ordinary PCM. If DynamicsProcessing fails, [Equalizer][eq] can approximate the curve within its reported band and gain limits.

## Pro+ custom EQ and a reproducible test

[OPPO India][oppo] documents Original Sound, Bass Boost and Clear Vocals. QuickBuds [lists 06A010][model] as [unconfirmed][coverage]. Its [protocol §17][wire] and [selection logic][pick] use `0406` for built-ins and `0418 02` with the full existing record for both editing and selecting it unchanged. No reviewed source establishes a second `0406 <custom ID>` step on this model. Avoid speculative writes.

On firmware **110.110.100**, the [recorded test](../VERIFICATION.md#physical-custom-eq) verified slot 8's edit and slot 9's reselection across reconnect. For [Android](../android/app/src/main/java/dev/encopod/BudsLink.kt) and [Windows](../windows/link.py), require a fresh matching `8122` record for **saved**, plus agreement between its selected flag and an independent `810F` ID for **selected**. Match both reply sequences. An ACK alone proves neither. Audible effect remains unknown.

1. At fixed low volume and fit, loop the same broadband sample. Use one media host and controller, no calls, fixed ANC, no player effects, normalization, routines or [Dolby if present][poco]. With phone EQ off, compare Original → Bass Boost → Original, then Original → existing contrasting custom curve → Original. Recheck after reconnect and on Windows with the headset mic closed. [Save on PC](../windows/README.md#custom-equalizer) only stores a draft.
2. Hold earbud EQ constant. Supplement the [silent test](../android/app/src/androidTest/java/dev/encopod/PhoneEffectDeviceTest.kt) with private PCM [AudioTrack][track] playback. Verify the [playing route][route] and compare flat → broad bass cut → flat. Restart each target player after connecting. Record session receipt, route, shared vs player EQ, control, readback and audible result separately.
3. Repeat without moving the earbud in a fixed measurement coupler. Compare bass relative to midrange against repeated flat runs. A uniform cut such as slot 7 primarily tests level. If only custom curves fail, compare HeyMelody on the same firmware if it offers them. Restore the original settings. The cause of unchanged sound remains unverified.

[class]: https://developer.android.com/reference/android/bluetooth/BluetoothClass
[perm]: https://developer.android.com/develop/connectivity/bluetooth/bt-permissions
[adapter]: https://developer.android.com/reference/android/bluetooth/BluetoothAdapter
[a2dp]: https://developer.android.com/reference/android/bluetooth/BluetoothA2dp
[hfp]: https://developer.android.com/reference/android/bluetooth/BluetoothHeadset
[le]: https://developer.android.com/reference/android/bluetooth/BluetoothLeAudio
[type]: https://developer.android.com/reference/android/media/AudioDeviceInfo
[am]: https://developer.android.com/reference/android/media/AudioManager
[device]: https://developer.android.com/reference/android/bluetooth/BluetoothDevice
[agatt]: https://developer.android.com/reference/android/bluetooth/BluetoothGatt
[find]: https://learn.microsoft.com/en-us/windows/win32/api/bluetoothapis/nf-bluetoothapis-bluetoothfindfirstdevice
[enum]: https://learn.microsoft.com/en-us/windows/win32/api/mmdeviceapi/nf-mmdeviceapi-immdeviceenumerator-enumaudioendpoints
[container]: https://learn.microsoft.com/en-us/windows-hardware/drivers/install/devpkey-device-containerid
[default]: https://learn.microsoft.com/en-us/windows/win32/api/mmdeviceapi/nf-mmdeviceapi-immdeviceenumerator-getdefaultaudioendpoint
[volume]: https://learn.microsoft.com/en-us/windows/win32/api/endpointvolume/nf-endpointvolume-iaudioendpointvolume-setmastervolumelevelscalar
[pause]: https://learn.microsoft.com/en-us/uwp/api/windows.media.control.globalsystemmediatransportcontrolssession
[classic]: https://learn.microsoft.com/windows-hardware/drivers/bluetooth/bluetooth-classic-audio
[wbatt]: https://learn.microsoft.com/en-us/windows-hardware/design/accessory-guidelines/bluetooth-accessory-guidelines/bluetooth-accessory-guidelines-battery-profiles-services
[wgatt]: https://learn.microsoft.com/en-us/windows/apps/develop/devices-sensors/gatt-client
[bas]: https://www.bluetooth.com/wp-content/uploads/Files/Specification/HTML/BAS_v1.1/out/en/index-en.html
[ids]: https://www.bluetooth.com/wp-content/uploads/Files/Specification/Assigned_Numbers.pdf
[dp]: https://developer.android.com/reference/android/media/audiofx/DynamicsProcessing
[fx]: https://developer.android.com/reference/android/media/audiofx/AudioEffect
[receiver]: https://developer.android.com/develop/background-work/background-tasks/broadcasts
[uid]: https://developer.android.com/reference/android/content/pm/PackageManager#getPackageUid(java.lang.String,int)
[helper]: https://github.com/aosp-mirror/platform_frameworks_base/blob/android-15.0.0_r1/services/core/java/com/android/server/audio/MusicFxHelper.java#L209-L235
[monitor]: https://github.com/aosp-mirror/platform_frameworks_base/blob/android-15.0.0_r1/services/core/java/com/android/server/audio/PlaybackActivityMonitor.java#L718-L748
[redact]: https://github.com/aosp-mirror/platform_frameworks_base/blob/android-15.0.0_r1/media/java/android/media/AudioPlaybackConfiguration.java#L371-L398
[cap]: https://developer.android.com/media/platform/av-capture
[suspend]: https://android.googlesource.com/platform/frameworks/av/+/refs/tags/android-15.0.0_r1/services/audioflinger/Threads.cpp#1414
[direct]: https://android.googlesource.com/platform/frameworks/av/+/refs/tags/android-15.0.0_r1/services/audioflinger/Threads.cpp#1543
[eq]: https://developer.android.com/reference/android/media/audiofx/Equalizer
[oppo]: https://www.oppo.com/in/accessories/enco-buds3-pro-plus/
[model]: https://github.com/spizganed/QuickBuds/blob/4c593a31a89005b0e9c334776f374cc2390a06bc/app/src/main/assets/models.json#L158
[coverage]: https://github.com/spizganed/QuickBuds/blob/4c593a31a89005b0e9c334776f374cc2390a06bc/docs/MODELS.md#L76-L84
[wire]: https://github.com/spizganed/QuickBuds/blob/4c593a31a89005b0e9c334776f374cc2390a06bc/docs/OPPO-PROTOCOL.md#L964-L988
[pick]: https://github.com/spizganed/QuickBuds/blob/4c593a31a89005b0e9c334776f374cc2390a06bc/core/src/oppo/eq_logic.rs#L7-L13
[poco]: https://www.mi.com/uk/support/faq/details/KA-528064/
[track]: https://developer.android.com/reference/android/media/AudioTrack.Builder
[route]: https://developer.android.com/reference/android/media/AudioRouting
