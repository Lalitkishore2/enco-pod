# Enco Pod 0.1.6 beta verification

## Current Android build 21

The [signed APK](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.21) is 3,364,303 bytes. Its SHA-256 is `a91d883f1aad65b814f78d4acd2fa59910f0d681177ae59e0c16b220b0ca2014`. The installed app ID remains `dev.encopod`, with minimum SDK 28, target SDK 36 and version code 21. The signing certificate matches build 20.

### First launch and updates

- A clean Android 16 emulator showed the setup page. Granting Nearby devices and declining notifications left Bluetooth usable and offered a Settings shortcut. The setup tests also cover skipping, persistence, review and large text on a narrow screen.
- I used a locally signed test build with an older version code to exercise upgrades to the published build 20. On Android 16, granting install access scheduled the idle jobs. Turning off Auto-update removed both. After re-enabling, Android reported an unmetered connection and a pending idle constraint. I moved the app to the background and triggered its scheduled job with the emulator's JobScheduler test command. Android installed the update without a manual confirmation. The installed bytes matched public build 20, permission choices survived and Downloads stayed empty. The timing of an idle window depends on the phone.
- On an Android 15 emulator, the same test build returned to Setup when I declined install access. After I approved access, Android opened its confirmation dialog. Cancelling left the previous build installed. Retrying installed the official build 20 with no APK in Downloads.
- After resetting only the emulator’s test data, I chose Silver and turned off automatic checks in the published build 20. Installing the signed build 21 kept both choices. I enabled automatic updates, allowed notifications and continued. After a cold start, the dashboard appeared directly, automatic installs remained enabled and Android still had the idle job. The installed APK matched the signed build’s checksum.

### Checks

- 224 unit tests passed. The updater tests cover altered and oversized content, incorrect version codes, wrong package or signer, rejected paths and automatic install opt-out. Debug and release lint each reported zero errors and ten existing dependency warnings.
- The 69 standard instrumentation tests passed on both Android 15 and Android 16 emulators. The two opt-in Bluetooth audio and route probes were skipped for this work. Android 16 ran during development. The final regression run and signed build 21 upgrade were on Android 15.
- The offline Play bundle passed signature, manifest and alignment checks for ten device configurations spanning Android API 28–36. It excludes the updater's Internet, network state, installation and boot permissions.
- All 30 website and player tests passed. The bundle test rejects a modified APK and checks both download links against the advertised version.

These were tests on Android emulators. Manufacturer policies can block or defer installation and require user confirmation. No physical phone was changed.

## Android build 20

The [signed APK](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.20) is 3,331,123 bytes. Its SHA-256 is `8e59ee0bc33ed44c925b7be6d60cdcf722e42f6ba14660f24b0a9dfdff1e8c70`. APK Signature Scheme v2 verified with the same certificate as build 19. The permissions are unchanged. Application ID `dev.encopod`, version 0.1.6-beta, code 20, minimum SDK 28 and target SDK 36.

### Device layouts and settings

- The [directory](android/app/src/main/assets/models.tsv) packaged in the APK matches the website source byte for byte. The 636 names and aliases span 47 brands. 311 entries have a profile for built-in settings, 14 more have a battery reader and 311 have phone controls only. A profile permits a check. Each control requires a matching reply.
- The layout tests cover Graphite and Silver, a 300 dp window with 145% font scaling, battery alignment, disabled controls during readback and the model's own noise options. Directory checks cover all four device categories, duplicate Bluetooth names, expanded cards, filters and unpaired devices. Connection preview tests include missing readings and a disconnected selection.
- An early test found that scrolling through an expanded headphone entry could hide the feature filter. The final directory keeps both filters visible above the results in normal-height windows. Short windows let the filters scroll to leave room for results.
- The unit suite includes single-sided reports, stale levels, charging flags and invalid bytes. The Fast Pair checks use Google's [battery representation](https://developers.google.com/nearby/fast-pair/specifications/extensions/batterynotification) and [device information event](https://developers.google.com/nearby/fast-pair/specifications/extensions/deviceinformation).

### Bluetooth simulations

- A virtual OnePlus Nord Buds 4 reported left, right and case levels plus seven settings. Its EQ preset changed from Serenade to Bass Mode and back to Serenade with readback. On the signed upgrade, the app retained the selected pair and Silver theme. The Sound shortcut opened the live controls. The receiver confirmed ANC → Transparency → ANC.
- A virtual OnePlus Nord Buds 3r omitted the product ID and reported the right bud only. The left side stayed blank. The app offered the four reported settings and omitted ANC. The virtual device confirmed Game mode on and off.
- Switching to a virtual boAt Rockerz Plus 450 ANC replaced the earbud meters with a single 76% reading. The signed APK read back six changes, returning noise control from Ambient to Off, spatial audio to Off and dual connection to On. See the [simulated device screens](GUIDE.md#reading-your-device-screen).
- The Android 16 emulator image with old pairings stalled while establishing its media route. On a fresh image the virtual Sesh ANC became the active media device. The opt-in permission test passed, including immediate route discovery after granting Nearby devices. The app displayed two sides and the case, and confirmed ANC → Stay-Aware → ANC, Game mode off → on → off and Music → Movie → Music.

### Test results

- 221 unit tests and 30 website and player tests passed. Android debug lint reported zero errors and ten dependency version warnings.
- Android 15 and Android 16 emulators each passed all 67 standard instrumentation tests with no skips. Android 15 upgraded from signed build 19. Android 16 upgraded from signed build 18, retained the saved Space A40 selection and opened the disconnected Sesh ANC page. Both installed APKs matched the local SHA-256.

### Phone EQ output on Android 16

The [opt-in audio test](android/app/src/androidTest/java/dev/encopod/BluetoothAudioProbeTest.kt) sent 12 identical input bursts through the Android audio stack to a virtual Sesh ANC. [Decoded SBC measurements](android/check_audio_probe.py) compare the 125 Hz level to the 4 kHz level in dB. All four paths passed the 6 dB contrast threshold on both sides of flat.

| Path | Flat | Bass up | Treble up |
| --- | ---: | ---: | ---: |
| Shared | +0.01 | +11.99 | −11.99 |
| Shared compatibility | +0.01 | +17.55 | −15.03 |
| Player | +0.01 | +11.99 | −11.99 |
| Player compatibility | +0.01 | +17.54 | −15.04 |

These checks cover emulated hardware, simulated protocol replies and the digital Bluetooth audio stream. The acoustic response of a physical preset, specific Android skins and other firmware versions still need testing on hardware.

## Android build 19

The [signed APK](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.19) is 3,291,319 bytes. Its SHA-256 is `360b6effed0bfe76079250c883666feece40cc73efcac9863a252c97c970820a`. APK Signature Scheme v2 verified with the build 18 certificate. Application ID `dev.encopod`, version 0.1.6-beta, code 19, minimum SDK 28 and target SDK 36. The permissions match build 18.

### Model coverage

- The [directory](android/app/src/main/assets/models.tsv) in the signed APK matches the website source byte for byte. It lists 636 names and aliases from 47 brands, including 311 earbuds, 300 headphones, 24 neckbands and one speaker.
- The unit suite checked each name against Android's model matching and hardware profile selection. There are 311 candidates for settings, 14 additional names with battery support and 311 with phone controls only. The counts include aliases. All three groups can use phone tools. A matching profile alone cannot verify a physical device.
- 212 Android unit tests and 30 website and player tests passed. All 22 UI tests passed on both Android 15 and Android 16 emulators. These include searching and filtering, distinguishing paired devices, opening the requested address, isolating saved profiles and handling unpaired models. Debug lint reported 0 errors and 10 dependency version warnings.

### Signed app on emulators

- Android 15 retained the boAt Rockerz Plus 450 ANC selection across the upgrade from 18 to the first build 19 candidate. Two paired devices, WH-CH520 and Sony WH-CH520, shared the same address ending. The initial candidate showed indistinguishable buttons. The final signed APK displayed the two Bluetooth names and opened the chosen device. The UI regression test checks both addresses.
- Android 16 upgraded directly from the published build 18 to the final APK. The soundcore Space A40 selection persisted and **Setup → Browse models** listed 636 names. Searching for A40 and choosing **Open controls** opened that paired device. On both Android versions the installed final APK matched the download checksum.
- The disconnected navigation test expects an empty selection. On Android 15 the first full run after Bluetooth testing had one failure because the debug app still had the simulated Sony selected. Choosing **Forget in Enco Pod** for that device restored the test condition. The full suite then passed.

### Simulated Bluetooth settings

On the Android 15 emulator, the debug app paired over Bluetooth with separate simulated audio receivers. We used the Buds screen and checked the command log and state read back by the app.

| Simulated model | Status read | Changes confirmed and restored |
| --- | --- | --- |
| boAt Rockerz Plus 450 ANC | 76%, firmware 1.2.3 | ANC, spatial audio and dual connection, six writes in total |
| Sony WH-CH520 | 72%, EQ off, no noise controls | Bass boost and back to Off, two writes |

An initial Sony simulator echoed a duplicate sequence after a write. The app left the change unconfirmed until a fresh read. The test now covers that failure. With independent message counters both preset changes were confirmed.

[Details of the supported settings](protocol/research/SETTINGS-19.md). These tests check app behavior with simulated replies. They cannot establish real firmware support or audible changes.

## Android build 18

The [signed APK](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.18) is 3,254,088 bytes. Its SHA-256 is `5a6f366bb0706ab59b056138f769f2485d6aaec0f05bf5bc7080e0b2f431398a`. APK Signature Scheme v2 verified with the build 17 certificate. Application ID `dev.encopod`, version 0.1.6-beta, code 18, minimum SDK 28 and target SDK 36. The APK permission list matches build 17.

### Signed app with simulated Bluetooth devices

On Android 15, the release APK upgraded from 17 to 18 with the AirPods Pro test selection and an existing EQ draft visible. The emulator paired with virtual audio receivers running separate Bluetooth command handlers. Each row below used the actual Buds screen. The simulated devices recorded a fresh read, one write and an independent status request for each setting change.

| Simulated receiver | Battery reported | Settings checked |
| --- | --- | --- |
| realme Buds T310 | L 89%, R 66% | Model 063C12. Changed Clear Vocals to Bass Boost and verified preset 1. The screen also displayed noise, Game mode, dual connection, wind reduction and 3D audio. |
| HONOR Earbuds 3 Pro | L 100%, R 84%, case 74% | Changed ANC Ultra to Off. The app also showed in-ear detection and the press-and-hold cycle. |
| EarFun Air Pro 4 | L 85%, R 80%, case 70% | Changed ANC to Ambient. The separate status response returned mode 2 and Ambient was selected on screen. |
| Anker soundcore Space A40 | L 100%, R 60%, case 15% | Model A3936 and firmware 06.43. Changed Off to ANC and enabled Game mode. Both changes were confirmed. |

These are synthetic values. None of those four physical models or firmware versions was tested here. The initial Space A40 session on Android 15 opened media but timed out on the settings connection. The app withheld settings. A newly paired simulator using the Anker name worked. Earlier Android 16 simulations timed out during media connection before settings could be read. Treat hardware and firmware support as provisional.

### Other checks

- Android 16 upgraded from the original signed build 17, retaining the Enco Buds3 Pro+ test selection. The general instrumentation suite passed 57 checks. Two opt-in checks passed separately on a clean Android 16 emulator with a simulated Sesh ANC, for 59 passes in total. Tests included switching model screens, hiding stale controls, identifying the correct companion app and grant-time route detection.
- On the clean Android 16 emulator the signed APK also displayed the simulated Sesh ANC battery, noise modes, Game mode and Music EQ. After switching devices, virtual Nord Buds 4 and Nord Buds 3r both omitted their product ID. The Nord Buds 4 screen showed both levels and seven settings including ANC and BassWave. The 3r screen showed a single right battery at 100%, three EQ choices, Game mode, dual connection and 3D audio. No ANC control appeared on the 3r.
- The virtual Sesh ANC received all 12 test bursts. The shared and per-player EQ paths each produced about +12 dB and −12 dB differences from opposite bass and treble curves. The two compatibility paths produced about +17.5 and −15 dB. These are decoded Bluetooth stream measurements in the emulator. Physical playback, fit and third-party player behavior were not measured.
- 205 Android unit tests passed without skips. Release lint reported zero errors and ten dependency version warnings. A separate local replay checked 22 sanitized [soundcore examples](https://github.com/spizganed/QuickBuds/blob/55cf5122086af59b6edc53b8bb29be1e088d6a5e/core/src/soundcore/demo.rs) for recognized models, nonempty battery readings and available controls.
- The [build 18 model directory](https://github.com/Lalitkishore2/enco-pod/blob/11aedefe235e78b9271f9b38d4631210ce41b19f/website/models.tsv) retains all 341 original names and their support categories. All 636 entries across 47 brands matched the compiled Android profile lookup, including the separate OPPO Enco Buds3 Pro+ integration. These include aliases and 323 entries with phone controls only. Physical verification is limited to the devices described here.
- In Edge, the directory fit viewport widths from 320 to 1280 pixels. Search, combined filters, clearing, keyboard navigation and brand expansion worked. With JavaScript disabled, the boAt group still opened with all 79 names.
- All 30 website, local player and audio tests passed. The offline Android bundle matched the APK signer and passed permission and alignment checks across ten delivery configurations from API 28 through 36. No Play Store upload.
- The iOS source, project metadata, privacy list, assets and curve checks passed. No iOS Bluetooth implementation was added. No Xcode build or iPhone runtime test was performed.

## Android build 17

The [signed update](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.17) is 3,221,320 bytes. SHA-256 is `005d66121c337c51018f05f83126b8b25c8003358db5aa5772e75f1a775fde7a`. APK Signature Scheme v2 verified against the existing release certificate. The application ID is `dev.encopod`, version 0.1.6-beta, code 17, min SDK 28 and target SDK 36. The list of Android permissions matches build 16.

| Check | Result |
| --- | --- |
| Android host checks | 179 tests passed with no skips, including 10 OnePlus/OPPO settings tests and 20 multibrand tests. Release lint reported zero errors and ten Gradle dependency warnings. |
| Release files | The signed offline bundle passed signature, permission and 16 KB native alignment checks. Ten configuration splits passed across API 28 to 36. No Play submission. |
| Android 15 | All 23 setup and multibrand UI checks passed. The signed APK upgraded from build 16 to 17 and retained the selected AirPods Pro test entry. This checks the saved selection only. |
| Android 16 UI | The first run had 55 passes, two opt-in Bluetooth checks skipped and one six-second timeout waiting for app choices in a custom EQ rule. The timeout repeated in isolation. After an emulator restart all 23 setup and device UI tests passed without code changes. The signed APK also saved and removed built-in and custom EQ rules for the emulator Clock app. The initial timing issue remains unexplained. |
| Android 16 Bluetooth checks | The first virtual link did not reach the active media state. After re-pairing a fresh simulated Sesh ANC, the initial Bluetooth permission test passed. The separate audio test and SBC analysis passed for all 12 bursts through shared EQ, player EQ and both compatibility modes. All 58 instrumentation cases passed across these runs. |
| Phone EQ signal | On the virtual Bluetooth output, shared and player EQ each measured +11.99 dB and -11.99 dB of low versus high contrast for opposite curves, with flat at 0.00 dB. Compatibility paths produced at least 15 dB contrast in both directions. This verifies processing in the test stream. A particular phone or music player can bypass Android effects. |
| Upgrade on Android 16 | In the Android emulator, the release APK upgraded build 16 in place and kept the selected Nord Buds 4. Both versions used the same simulated A2DP and RFCOMM device. Build 16 displayed both batteries at 100% and no controls. Build 17 displayed noise control, Earbud EQ, in-ear detection, dual connection, 3D audio, BassWave and Game mode. |
| Nord Buds 4 | Switched ANC to Transparency, selected Bass Mode, toggled Game mode, in-ear detection, dual connection, 3D audio and BassWave. All seven changes produced one write each with matching reads. A repeat refresh with the noise response suppressed left the other six controls available. |
| Nord Buds 3r | On build 16 the trace stopped after the unanswered product query. The settings card displayed "No settings reported". On build 17 the same peer returned only R 100% and exposed four controls. Selecting Serenade and toggling Game mode, dual connection and 3D audio each produced a single write with a matching readback. No ANC or in-ear control appeared. |
| Other simulated Android 16 headsets | Sesh ANC loaded controls before battery. Stay-Aware, Game mode and Movie were confirmed. Galaxy Buds2 Pro returned Ambient, Game mode and Treble boost after the respective changes. Both displayed the three reported levels. |
| Missing battery reply | On FreeBuds 5i, deliberately ignoring the battery request prevented the initial automatic read. **Read earbud settings** loaded noise controls without repeating that battery request. Awareness was confirmed and remained selected after restoring the three battery levels. |
| Physical OPPO Enco Buds3 Pro+ | A direct Windows read and a second read from the signed Android 16 app through a local read-only Bluetooth relay returned the same earbud percentages, active EQ, noise setting, Game mode and dual connection on firmware 110.110.100. Touch, hold and custom preset replies were received. No device setting was written. The Android audio endpoint was simulated. |
| Other platforms | All 29 player and site checks and 15 Windows name and routing tests passed. The iOS validator checked Swift syntax, scheme, target files, privacy descriptions and EQ parity. An Xcode build and physical device tests remain outstanding. |

The five simulated headsets use synthetic replies based on the [documented model profiles](protocol/BATTERY-FIND.md#settings-in-build-17). Simulations check routing, command bytes, state and UI. They cannot verify acoustic effects, wear sensors or the firmware installed on a physical pair.

## Android build 16

The [signed APK](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.16) is 3,204,936 bytes. SHA-256 is `f33e4e089de35001567e4be938a754936e3bea19a2769746f296b7ee92c87805`. The package is `dev.encopod`, version 0.1.6-beta, code 16, min SDK 28 and target SDK 36. APK Signature Scheme v2 verification passed with the existing release certificate. The manifest permission list is unchanged from build 15.

| Check | Result |
| --- | --- |
| Android build | 166 unit tests passed. Release lint reported zero errors and ten dependency warnings. New tests cover missing and contradictory OnePlus IDs, Samsung basic status, boAt framing and confirmation, private signal expiry, AirPods orientation, Fast Pair reports and companion links. |
| Website, Windows and iOS | 29 player and site checks and 15 Windows Bluetooth and name tests passed. The iOS validator checked project files, Swift syntax and curve parity. An Xcode build and device tests remain outstanding. |
| Release files | Inspection of the APK confirmed package, version and SDK levels. The separately signed offline bundle passed bundletool, signer, permission and 16 KB alignment checks. Split extraction passed for ten configurations across API 28–36. No Play submission was made. |
| Android 15 upgrade | Selected a simulated Sesh ANC and applied Deep bass in build 15. Installing signed build 16 over it preserved both choices. The Buds tab displayed L 88%, R 60%, Case 51% and automatically loaded noise control, Game mode and the Music EQ preset. |
| Android 15 virtual AirPods | With a separate private advertiser sending a synthetic AirPods Pro 2 status, the signed app showed an unverified candidate. Selecting it showed approximate L 30% charging, R 80% and Case 50%. The values disappeared after the advertiser stopped. |
| Android 16 virtual Nord Buds 4 | A simulated A2DP device advertised the OnePlus control service. It answered the handshake, ignored the product ID and returned battery parts in a different order, including a charging bit. The Buds screen displayed L 86%, R 90%, Case 39%. The capture showed only three read requests. The connection offered no unverified writes. |

The release APK inspection recorded 3,210 classes and 87 resources. The local evidence identifier is `ev_cb4cf54b93d68bbceecbec1eb147029b105163b61e1050be30b28f23f23c62e1`.

The regular debug suites on Android 15 and 16 each reported 58 tests, including 56 passes and two opt-in Bluetooth checks. Both opt-in checks then passed separately on both versions. The first run of the permission test assumed the route address was always masked. A probe confirmed that the Android 15 image exposed the correct address before permission, while the Android 16 image initially masked it. The test now validates the address against the selected pair in either case and still requires masking on the Android 16 test image.

### Phone EQ output on Android 15 and 16

The [virtual Bluetooth probe](protocol/ANDROID-SIGNAL-EQ-UPDATES.md#repeat-the-bluetooth-audio-test) sent twelve test bursts to a silent simulated Sesh ANC. Measurements below are the low-to-high level difference in the decoded Bluetooth audio in dB. The test exercised the six-band **Use on phone** conversion with deliberately opposite curves. All four combinations met the required 6 dB contrast in both directions. This checks Android's output in the test environment. Apps that bypass Android effects and real earbud firmware can still behave differently.

| Android | Audio path | Flat | Bass curve | Treble curve |
| --- | --- | ---: | ---: | ---: |
| 15 | Shared | 0.00 | +12.00 | −12.00 |
| 15 | Shared with Compatibility EQ | +0.01 | +17.52 | −15.04 |
| 15 | Player session | +0.01 | +12.00 | −12.00 |
| 15 | Player session with Compatibility EQ | +0.01 | +17.54 | −15.07 |
| 16 | Shared | 0.00 | +11.99 | −11.99 |
| 16 | Shared with Compatibility EQ | 0.00 | +17.54 | −15.03 |
| 16 | Player session | 0.00 | +11.99 | −11.99 |
| 16 | Player session with Compatibility EQ | +0.01 | +17.54 | −15.05 |

### Private address regression on Android 16

In the lab a second simulated radio used the same Nord Buds name and a separate address. Android delivered 25 events in one scan, but the first implementation showed none. A test probe measured +20 dBm, complete reports and fresh timestamps. Bluetooth advertisements accept [−127 through +126 dBm](https://developer.android.com/reference/android/bluetooth/le/ScanResult#getRssi()). The fix separates this range from Classic link RSSI, where zero can be neutral.

After upgrading the Android 16 emulator from build 15 to signed build 16, the paired Nord reported 86%, 90% and 39%. Selecting the nearby signal displayed a separate unverified Fast Pair report of 70%, 25% and 9%. Stopping that second radio cleared the candidate within six seconds. These are simulated readings, unrelated to any real person's batteries.

### Physical OPPO checks

On an Enco Buds3 Pro+ with firmware 110.110.100, the earbud protocol and a read-only Fast Pair Message Stream both returned 100% left, 100% right, case unavailable. A separate same-name BLE signal had a median near −47 dBm. Its address did not match the bond or the address supplied by the stream. The app treats a name-only candidate as unverified. A phone-side signal measurement with these physical buds remains unconfirmed.

The earbuds acknowledged existing EQ changes through both selected-ID and preset-list reads. Reconnecting confirmed that Clear Vocals was restored with the original three curves intact. Two slots had identical gains across all six bands. The third raised the high end despite its Bass label. A brief low-volume microphone comparison produced inconsistent levels. Repeated Original Sound trials differed by about 24 dB at 1 kHz. The measurements cannot establish whether this firmware audibly applies the saved gains. No microphone recording was kept.

### Scope

The new [boAt, OnePlus, Samsung and Noise paths](protocol/MULTIBRAND-16.md) and [Apple broadcast support](protocol/BATTERY-ADS-16.md) need checks against physical devices and firmware revisions. Noise Audio and Apple support links do not enable private firmware commands. A permission or store restriction on the phone can prevent direct APK installation. The web player processes audio opened in the player.

## Android build 15

The [signed update](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.15) is 3,188,488 bytes. SHA-256 is `94fdee13984beef0100b353a9f2e5c62d80a094410b1a2bd8361799cc6929bcd`. The package is `dev.encopod`, min SDK 28 and target SDK 36. APK signature verification confirmed the same v2 signer as build 14. The only additional permission is Internet for the direct APK's [update checker](protocol/ANDROID-SIGNAL-EQ-UPDATES.md#app-updates).

| Check | Result |
| --- | --- |
| Unit tests and release lint | 155 tests passed. Zero lint errors and ten dependency version warnings. A regression test reproduced reset bands on the old engine and verified readback after recovery. |
| Play bundle | The separate offline AAB passed bundletool, matching signer, manifest and 16 KB alignment checks. All ten device configurations across API 28–36 passed split extraction. The web update endpoint was absent from the bundle's DEX files. No Play submission was made. |
| Website and player | 29 tests passed, including the download links, checksum record and privacy information. The iOS metadata and source validator also passed. It does not run Xcode or iOS. |
| Android 15 | The signed APK upgraded build 14 in place and reached GitHub Pages with automatic checks on. The debug suite passed 55 tests with the two virtual Bluetooth tests skipped. Both Android versions recorded 28 EQ readbacks in their regular suites. |
| Android 16 | The signed APK upgraded build 14 in place. In Setup, the daily check started on and reached the live Pages file. The disabled setting survived a force-stop. A manual check worked with automatic checks off. The debug suite passed 55 tests with two opt-in tests skipped. Both opt-in tests then passed on the virtual Sesh ANC, covering the first Bluetooth grant and the EQ output. |
| OPPO simulator | Simulated confirmed saves copied the selected bands to Phone EQ with the option on. Failed saves and opted-out saves left it off. Using a saved slot on the phone produced no additional hardware write. |
| Bluetooth audio | Identical PCM passed through the normal six-band conversion, stored settings and playback engine. The [captured SBC test](protocol/ANDROID-SIGNAL-EQ-UPDATES.md#repeat-the-bluetooth-audio-test) passed on Android 16. |
| Signal and brand handling | The signed app selected a simulated Sesh ANC and displayed the fixture's 88% left, 60% right and 51% case levels. Diagnostics omitted HeyMelody. A matching virtual Bluetooth link produced a live RSSI of −8 and a labeled last reading at timeout. A second search cleared the old value. Virtual radio levels do not establish accuracy or range on real devices. |

The 125 Hz to 4 kHz level ratios below are measured in the decoded Bluetooth stream. Each row uses the same three synthetic tones as input.

| Virtual Sesh ANC on Android 16 | Flat | Bass up, treble down | Bass down, treble up |
| --- | --- | --- | --- |
| Android shared | +0.01 dB | +11.99 dB | −12.00 dB |
| Player session | +0.01 dB | +12.00 dB | −12.00 dB |
| Shared compatibility | 0.00 dB | +17.54 dB | −15.03 dB |
| Player compatibility | +0.01 dB | +17.55 dB | −15.03 dB |

These measurements cover the app's phone effect on an Android emulator and a known AudioTrack. They cannot establish a response on the OPPO hardware, an OEM's Android audio stack or third-party players that bypass effects. No physical device was connected during these tests.

The indexed package inspection used JADX headless 0.7.1. Baseline evidence ID `ev_863d53850140e42dacecda1b431c9850d36864b8367897f3ddea7f7443f66c5c`. Build 15 evidence ID `ev_484e40d5168f146d39b2d653d3ba03b184fd19e3939d7f453bac1bf08f4c95c1`.

## Android build 14

The [signed Android update](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.14) is 3,171,700 bytes. SHA-256 is `52dd37b5a30726f1869468a10f74638aeb602c4b8352295163b690a42d5bd452`. Its package, v2 signing certificate and requested permissions match build 13. The minimum SDK is 28 and target SDK is 36.

| Check | Result |
| --- | --- |
| Android unit tests and release lint | 148 tests passed. Lint reported zero errors and ten dependency version warnings. |
| Android 15 and 16 emulators | The signed APK updated build 13 in place and launched on both. The debug suite completed on each with 54 passing tests and one opt-in test skipped. Each recorded 28 EQ readbacks. The opt-in first Bluetooth grant test then passed separately on Android 16 with a simulated Sesh ANC. |
| Simulated Sesh ANC on Android 16 | The signed app read left 88%, right 60% and case 51% automatically and on refresh. This used synthetic Airoha responses. See [battery source limits](protocol/BATTERY-FIND.md). |
| Simulated Bluetooth speaker | A second, generic A2DP speaker used HFP battery indicators. A report of 81% stayed off the Sesh screen. Selecting the speaker showed changes to 67% and 39% on Android 16 and 53%, 0% and 78% on Android 15. A level sent before the app starts may only appear after the next change. |
| Find sound | Decoded SBC audio on the Android 16 headset and speaker receivers contained twelve rising pulses per full run. Stop cut a second run short. Disabling Bluetooth cut a third run short and removed stale controls and battery values. The speaker run also completed on Android 15. |
| Player and site | 29 tests passed, including Web Audio processing, BLE reply handling, device mixes, queue actions, offline fallback, QR, policy and APK verification. A headless Edge test exercised 320, 390, 820 and 1320 pixel layouts, Find start, stop and completion, a simulated Bluetooth battery, mix persistence, local playback, device changes and timer extension. |
| Download investigation | Three complete build 13 transfers from the test PC took 0.41–0.72 seconds. The release redirect used 0.10–0.40 seconds. The website now serves a verified copy directly and offers GitHub as a fallback. Phone, carrier and scanner delays were not reproduced. |

These are simulated device checks with real Android Bluetooth and audio stacks. The new battery commands and playback still need confirmation on physical earbuds and speakers. The browser checks used a mocked GATT peripheral. Native iOS validation checked sources and project metadata only.

## Android build 13

The [signed update](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.13) uses package `dev.encopod`, version code 13, minimum SDK 28 and target SDK 36. The 3,155,300-byte APK has SHA-256 `38684e9cd7d095de5eb25c0b384078b5b998f03149d86aa6f755b62566ae0766`. The v2 signer and requested permissions match build 12.

| Check | Result |
| --- | --- |
| Physical Sesh ANC | Windows read its advertised serial service, noise and Game mode modules, AB1562 chip, four EQ groups and active group. No setting commands were sent. |
| Physical Enco Buds3 Pro+ | Windows received capabilities, product ID, two battery readings, noise mode, EQ, Game mode and dual connection. No setting commands were sent. |
| Android unit tests | 144 passed. Covered stale and corrupt replies, model mismatches, invalid options, signed tone ranges, preset tables, mode changes and missing confirmations. Lint reported zero errors and ten dependency update warnings. |
| Samsung captures | A separate local replay parsed both battery levels and model-specific controls from all eight GalaxyBudsClient extended status samples. No commands were sent during replay. |
| Android interface | API 35 and 36 each passed all 53 standard instrumentation checks, including the hardware EQ picker and unknown-device fallback. The separate opt-in first-grant routing check passed on API 36 with a simulated Sesh ANC. The initial API 36 Back test failed while a launcher system dialog held focus. Closing that dialog and rerunning the full suite resolved it. Each API returned 28 successful EQ driver readbacks. This measures settings, not audibility. |
| Signed upgrade | Both Android 15 and 16 emulators upgraded in place from version code 12 to 13 and launched. The API 35 install still offered to resume its custom EQ draft. |
| Simulated Bluetooth | Signed APK and Bumble over Android netsim. API 36 selected Sesh ANC, read four preset choices, changed Music to Movie, ANC to Stay-Aware and Game mode on, then restored all three and refreshed. API 35 read L/R/case on simulated Huawei FreeBuds 5i and confirmed Awareness to ANC and back. A second headset with Android's masked address was excluded from the picker and received no serial requests. |
| Web and iOS | All 23 website and web audio tests passed. All 15 offline Windows endpoint and routing checks passed. The iOS validator checked Swift syntax, project membership, assets, metadata and ten shared presets on Windows. No native iOS build or XCTest run was performed. |

The physical checks used a PC and did not exercise Android Bluetooth permissions or OEM routing. No physical OnePlus 12R, POCO X6 Neo or iPhone was available. The boAt Rockerz 518 and Bose SoundLink Mini II were paired but offline. Simulator results do not establish audibility, hardware latency or physical firmware support. See the [evidence index](protocol/APPS.md) and [per-model limits](protocol/COMPATIBILITY.md#android-hardware-controls).

## Android build 12

The [signed update](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.12) uses package `dev.encopod`, version code 12, minimum SDK 28 and target SDK 36. The 3,122,500-byte file has SHA-256 `42310379436547b13f154db6d4b74407b755bba78eafa3dd359167cf7004e123`. The v2 certificate matches build 11.

| Check | Result |
| --- | --- |
| Android checks | 133 unit tests passed. Release lint reported no errors and ten dependency update notices. Android 15 and 16 each passed 51 routine instrumentation checks with 28 EQ readbacks per OS. The permission check ran separately on Android 16. |
| Signed update | Upgraded in place from build 11. Android 16 retained Sesh ANC and the Warm mix and confirmed Stay-Aware and ANC against the simulator. Android 15 retained its offline Cinema draft. |
| Site and other platforms | 23 site and player tests passed. The static iOS checks covered project membership, metadata and matching EQ values. Only the Xcode build number changed. No Swift build, XCTest run or iPhone hardware test was performed. |
| Profiles | A test reproduced EQ leaking to a second pair in build 11. The updated test restored the original mix, A/B version, balance, ceiling and disconnect preference on return, while sharing only the library among the tested settings. It also checked forgetting one device. |
| Three simulated outputs | Android 16 paired with three Bumble SBC audio sinks through the emulator radio. Sesh ANC used Deep bass. Room speaker started flat, then retained Voices. An invented headset, Orchid TWS, started flat and kept Cinema across a debug app update. The speaker and unknown headset received no Skullcandy settings UI. |
| Call | During a simulated incoming call Android reported `MODE_IN_CALL`. Selecting Deep bass wrote no earbud commands. After hangup Android accepted the stored EQ on the selected route. |
| Experimental hardware | A simulated Sesh ANC exposed the Airoha serial service. The app read both settings, requested Stay-Aware, Off and ANC, switched Game mode on and off and confirmed the simulated results. Unit tests covered stale and failed replies, a changed route, mismatched readback and malformed frames. |
| Permission grant | With three devices connected and Sesh ANC active, the first route callback could still have a masked address. Waiting without refreshing did not fix it. With one conditional retry, the original opt-in permission test passed six consecutive times. |

The simulator implements the expected protocol. It cannot verify the model-specific encodings, voice prompts, physical noise cancellation or latency. This build was not tested on physical Skullcandy earbuds, a OnePlus 12R or a POCO. Android effect readback does not establish the audible result in every player. See [protocol sources and limits](protocol/COMPATIBILITY.md#skullcandy-beta).

## Android build 11

The [signed APK](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.11) uses package `dev.encopod`, version code 11, minimum SDK 28 and target SDK 36. The 3,105,952-byte file has SHA-256 `325185132b4c37d789a170cf95583626d6359fc218678a49390d7d03ba2ef852`. The v2 signing certificate matches build 10.

| Test | Result |
| --- | --- |
| Android unit tests and lint | 127 unit tests passed. Release lint reported zero errors and ten dependency updates. |
| Android emulator | Android 15 and 16 each passed 48 routine checks, with 28 EQ readbacks per OS. The additional Bluetooth permission test passed separately on Android 16. |
| Picker and switch | With the old headset offline, opening the picker started a foreground service in build 10. Build 11 kept the session count at zero until selection. Selecting the active headset showed the correct media controls. |
| First Nearby devices grant | The original app could keep the active headset address masked until the system media route changed. The new test reproduced the failure, then passed after a route refresh. The normal permission dialog and first headset tap also worked. |
| Multiple devices | The signed build retained the headset selection on Android 16 and the Cinema draft on Android 15 during in-place upgrades from build 10. Eight alternating headset and speaker selections kept the same process. Only the active media output had controls. The active speaker could not enable Live Listen. A missing battery reading showed a fallback message. |
| Recovery | An intentionally induced exception in the debug app paused automatic reconnection. The local note appeared in Diagnostics. Clearing it and retrying restored the headset controls. This does not cover native crashes or Android terminating a process without a Java exception. |
| Web | All 23 site and web player tests passed. The online privacy page matches the app. |

The signed app stayed open throughout the simulated switching tests. The exact crash reported on a physical phone remains unconfirmed. The switching and permission problems were reproduced independently. No phone crash log was available.

## Repeating the Bluetooth picker check

Use a dedicated Android 16 emulator with Bluetooth enabled. The checks used [Bumble Android netsim transport](https://google.github.io/bumble/transports/android_emulator.html) with SBC sinks and no speaker output on the host. Pair two simulated Classic A2DP headsets and one speaker in Android settings. Set the first headset as the active media output. For this test the headset labels were Sesh ANC and Other buds, and the speaker was Room speaker.

1. Grant Nearby devices. Choose the active headset in the app. Check for the media keys and the **Audio connected** status.
2. Select the second headset in the app and take it offline. Wait for **Disconnected** before opening **Switch audio device**. The app should keep the previous connection stopped while the list is open.
3. Choose Sesh ANC. Check that its name appears with the playback controls. Choose the speaker while the headset remains the active system output. The app should ask for the matching media output and hide the playback keys.
4. Switch back and forth and check the process stays alive. Change the Android media route to the speaker and verify that only the selected output gets controls.
5. For error recovery, use a disposable debug install. Induce a controlled process exception with a device selected, reopen, review **Setup → Diagnostics**, clear the error and use **Retry connection**. Automatic retries should remain paused until an explicit action.

These virtual devices exercise Android pairing, the Bluetooth profile service and the audio route. They do not run any branded headset firmware or OxygenOS.

The additional permission regression uses the dedicated emulator above. Begin with Nearby devices denied to the debug app and the simulated Sesh ANC selected in Android. Run AndroidJUnitRunner with `-e class dev.encopod.BluetoothGrantDeviceTest -e virtualBluetooth true`. The test grants Nearby devices to the debug app. The ordinary suite skips this check unless the virtual Bluetooth fixture is explicitly enabled.

## Earlier Android build 10

The [signed Android update](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.10) has package ID `dev.encopod`, version code 10, minimum SDK 28 and target SDK 36. The APK is 3,089,408 bytes with SHA-256 `e54f45b8bcc59d86c9de80d8d23815a6228c41b24055f12613e881b23998216f`. Its v2 signature uses the [same certificate](SECURITY.md) as build 9.

- Android passed 125 unit tests. Release lint reported zero errors and ten dependency update notices. Cases cover duplicate names, unknown devices, classic and LE Audio, cars, masked addresses, multiple routes and loss of a selected output. The tests check that a speaker can be used for media while private playback and microphone forwarding stay unavailable.
- Android 15 accepted the signed build 9 to 10 upgrade. The first install time and the Cinema draft were retained. All six gains matched the expected values.
- The Android 15 and 16 emulators each passed all 44 instrumented tests. The EQ tests confirmed 28 readbacks on Android 15 and 28 on Android 16. The signed release also launched on both versions. Readbacks confirm effect settings. Measuring the sound at the ear requires a separate acoustic test.
- [Windows verification](windows/VERIFICATION.md) covers 89 automated tests and ten live routing changes across four devices. The OPPO pair also confirmed all noise modes, all factory EQ presets and both Game Mode states. Windows audio meters show signal delivery. They cannot verify acoustic output.
- The player and site passed 23 tests in five consecutive runs. The 76 offline audio renders per run cover all ten presets at six rates from 8 to 96 kHz, custom EQ, channel separation, mono downmix and bypass. At 44.1 and 48 kHz, 63 Hz relative to 2 kHz measured +5.46 dB for Deep bass, −7.80 dB for Dialogue and 0.00 dB for bypass.
- Static iOS validation checked Swift syntax, project membership, metadata and preset parity. Native iOS compilation and device tests still need Xcode.

The Android tests used emulators. The physical Bluetooth devices were attached to Windows. These checks cannot certify every Android audio driver, iPhone, headset, speaker or firmware.

## Earlier Android build 9

The [published APK](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.9) is 3,089,408 bytes. It has SHA-256 `f33ef491d99471974d888d2ee469d832e6be66ba7edcf1c16059c14ab34187f7`. Its package ID is `dev.encopod`, version code 9, minimum SDK 28 and target SDK 36. The public download matches the tested file and the [existing signing certificate](SECURITY.md).

The Android 15 emulator accepted an in-place upgrade from build 8. See [Android checks and limits](play/testing.md) for the emulator and audio test results.

## Earlier build 8

The beta begins a new public version series and retains the prior Android package name and signing key. Its Android sources match the signed build. The earlier 1.6.0 evidence is archived below.

| Area | What was checked |
| --- | --- |
| Android | All 114 unit tests passed. Release lint reported zero errors and ten dependency update notices. The signed APK has version code 8, version name `0.1.6-beta`, minimum SDK 28, target SDK 35 and the same v2 certificate as build 7. |
| Upgrade | On an Android 15 emulator the signed APK installed directly over 1.6.0. The original install time and all six Cinema draft gains matched. No app crash was logged. The 43 instrumented tests below ran on the preceding build. |
| Website | On a local Edge test origin I checked 11 widths from 320 through 1440 pixels. I loaded a silent WAV, played and paused it, switched all five presets, copied a link and verified the receiver waited for confirmation, then applied and undid the curve. |
| Web audio | Twelve tests passed across the player and website. These include offline renders at 44.1 and 48 kHz, profile link validation, QR round trips and static build checks. |
| Windows | All 69 offline unit tests passed. The public release includes Windows source. |
| iOS | The project passed syntax, target, asset, version and preset checks. Xcode uses marketing version 0.1.6 and build 8. The app displays the beta label. A native build and XCTest run require a Mac. |

The APK has SHA-256 `b01474fea3b0845cc21d5613275d22e9e9fb6bc8305c09cf23571deb861e924b`. See [signing and privacy](SECURITY.md). The checks do not establish a Play Protect verdict, audibility in every player, or support for vendor-specific controls on other earbuds.

# Archived 1.6.0 verification

## EQ transfer

The QR contains plain text. For example, Cinema is `EP1-9987657878-5.Q2luZW1h`. Each of the ten digits in the middle is the band gain plus six in base 13. Band order is 31, 63, 125, 250, 500, 1000, 2000, 4000, 8000 and 16000 Hz. The check digit is the sum of each digit times its one-based position modulo 13. The optional suffix is an unpadded base64url encoding of the UTF-8 name. Unsupported names are left off when exporting. Malformed inbound names are rejected. A short code imports under Shared EQ.

Only share a name you are comfortable disclosing. The text is readable by anyone with the QR. The check digit detects a single changed gain digit. It does not prove identity or validate the label. Each receiver shows a preview before it changes a local slot.

- Using the exact web files committed for private hosting, I rendered 12 QR images and decoded them with the compiled Kotlin implementation and ZXing. I rendered each again through Kotlin and decoded those pixels with the web player’s local QR reader. All names and all ten gains matched for ten built-in curves, a multilingual name with emoji and a 32-character CJK name.
- The local web page passed seven Node tests plus two offline Web Audio renders. The hosted copy passed the seven functional tests. These cover QR pixels, bad data, profile and queue behavior, explicit confirmation, undo and bypass. No live mobile browser, physical camera or audio output was tested. No photo or track is uploaded by the QR player.
- The [Apple project](ios/README.md) passed its Swift grammar, target, plist, icon, version and preset checks. Nine XCTest methods are included. Apple compilation, XCTest execution and physical iPhone testing are unavailable on this Windows host. Camera access on iOS is optional. A photo picker and text entry provide alternatives.

## Android

The previous APK declared `BIND_NOTIFICATION_LISTENER_SERVICE` for optional spoken app names. [Google documents](https://developers.google.com/android/play-protect/warning-dev-guidance) that such access can block app installation from certain sources. The direct app no longer includes a listener or notification access settings. Its own battery reminders and service notifications are independent. The separate store target retains the speech feature and was not published.

The new APK uses version code 7, min SDK 28 and target SDK 35. The v2 signing certificate matches 1.5. The release guard rejected the older manifest. The 1.6 package has no cross-app notification reader, accessibility service, SMS, Internet, camera or photo library read permissions. It still requests Bluetooth and uses existing feature-specific permissions for optional microphone, background overlay, location and app usage functions.

All 114 Android unit tests passed. Debug, release, store and lab lint reports had zero errors and ten dependency update notices each. The Android 15 emulator passed all 43 instrumented tests. These include EQ band readback on silent audio, handling unnamed and duplicate devices, preventing unsupported hardware commands, validating codes and undoing an import. A readback alone cannot confirm what you hear with a specific music app.

I installed the signed APK over 1.5 on the emulator. The original installation time and the custom EQ draft survived the upgrade. The web reader decoded the full [Android share screen](preview/ShareEQ.png). I picked a web-generated Cinema QR image with the Android system picker and confirmed the [name and gains in the preview](preview/ImportEQ.png) before cancelling. After I closed the preview, the EQ was still off with Flat selected. There were no app crash entries.

The emulator does not verify a Play Protect verdict or hardware behavior on a physical Poco. If the 1.6 package is blocked or marked harmful, do not install it. Keep device protection on and use the web player while investigating the warning.

APK SHA-256 `22f9b160d18ba4a03e989b4be508ccd855d3a1062f6723275227dbc8e333def1`.

# Archived 1.5.0 verification

## Android phones and tablets

The APK keeps package `dev.encopod`, uses version code 6 and targets API 35. The minimum is now API 28 (Android 9). The package contains ARM64, ARMv7, x86 and x86-64 native libraries. Bluetooth, Bluetooth LE, microphone and location hardware are optional. Features that depend on these still need a sensor, a service and appropriate consent.

The previous Android 10-only calls included three-argument foreground services, playback-capture policy and navigation-bar contrast. The Android 9 paths passed the following checks.

- 110 local unit tests passed with no skips.
- Three API 28 Robolectric tests opened the dashboard, background settings and player panel and verified the media attributes on the older API. A fourth host test exercised the compact navigation at 640 × 280 dp. This is an Android 9 software model. It does not test a physical device.
- Debug, lab and release lint each reported zero errors and ten dependency update notices.
- All 41 Android 15 instrumented tests passed, including the compact-window test. I installed the signed update over 1.4 on the emulator and verified the original install time and all six Cinema draft gains were unchanged. I inspected the [phone view](preview/Android15.png), changed the test display to 1600 × 1200 at 280 dpi, opened the [side navigation](preview/Tablet15.png), [Sound](preview/TabletSound.png) and Setup, then restored the original 1080 × 2400 display at 420 dpi with [Background access](preview/Background15.png) still open. There were no app crash entries. The physical phone was untouched.
- The signed package passed APK signature verification with the same v2 certificate as 1.4. Package inspection found no Internet permission, test runner, lab service or debug flag. SHA-256 `4ad02f6041c95b3a182797f55ccbbe06a49a15e1a0b70f8e4d9258008d78777a`.

Run the three Android 9 checks and the additional wide-window test from the android directory.

```text
gradlew.bat testDebugUnitTest -PhostUi --tests "dev.encopod.Android9*" --tests "dev.encopod.UniversalUiTest.wideWindowsKeepNavigationBesideContentWhenHeightIsScarce"
```

## iPhone and iPad

The [Xcode project](ios/README.md) targets iOS and iPadOS 15+. The shared scheme references both app and test targets. A Swift syntax parser accepted the five implementation files and one test file. The project parser checked target membership, resource lists and scheme IDs. Other checks read the Info and Privacy property lists, verified the opaque 1024 px app icon and compared all ten preset curves against Android and web. Run `python ios/validate.py` with the dependencies listed in the project guide to reproduce them.

This machine is running Windows with no available Apple SDK or iOS simulator. The Swift code has not been compiled, the six XCTest methods have not run and there is no Apple-signed build. An Apple build host, provisioning and physical testing remain necessary before distribution.

## Private browser player

Five Node tests passed for the self-contained file and the version prepared for private hosting. They exercise presets, 390 grouped gain edits, storage errors, file and queue behavior, timer and graph routing. The host reported successful owner-only publication. Profile settings are browser-local.

Two further Web Audio checks ran the player’s filter graph in a Node offline audio context. A generated two-tone buffer replaced the file source. At 44.1 and 48 kHz, the difference in gain at 63 Hz relative to 2 kHz was +5.46 dB with Deep bass, −7.80 and −7.81 dB with Dialogue, and 0.00 dB with bypass. These numbers describe the rendered samples, before a device sends anything over Bluetooth. They do not verify mobile Safari, Chrome playback, the physical Poco or any particular earbuds. No user music was used.

```text
node --test web/check.cjs
node --test web/check-audio.cjs
```

The second command needs `node-web-audio-api` 2.3.0 as a test dependency. The browser app itself has no third-party runtime dependencies.

The mobile update leaves the existing Windows 1.4 portable build unchanged. It adds no new writes to earbud storage. Earlier hardware sessions and their limitations are archived below.

# Archived 1.4.0 verification

## What changed

- Both controllers now distinguish a stored profile from a selected one. A matching post-write profile and selection flag must agree with the active preset ID. Stale selections no longer justify an Active label. The regression cases reproduced false confirmations in the 1.3 logic.
- Unknown models can use OS audio functions. The OPPO protocol stays off for these devices. The Android picker includes duplicate and missing names. OPPO controls also require a working control connection and appropriate capability data. [Device support](protocol/COMPATIBILITY.md) covers the individual limits.
- Android can attach phone EQ to cooperating playback sessions, fall back to an output effect, or map the curve to the standard equalizer with **Compatibility EQ**. [Playback instructions](README.md#if-the-music-sounds-unchanged) cover the in-app comparison and both effect paths. PC drafts are local and can be exported for Equalizer APO. They do not install a Windows effect.

## Results

- Android unit tests passed 109 of 109 without skips. Gradle assembled the debug and instrumented builds. Debug, lab and release lint reported zero errors and the same ten dependency version warnings per variant.
- Android 15 emulator tests passed 40 of 40 with no skips. These include the chooser with duplicate and unnamed devices, generic control visibility, saving and selecting simulated OPPO slots, the player panel intent, per-device history, compatibility mode, large text and the phone editor. The emulator reported three verified stereo reads on a stopped private track, one on an announced player session, four shared reads (Cinema, Dialogue, Flat, Cinema) and three standard equalizer reads (Deep bass, Flat, Dialogue) on its five-band driver.
- The flat and processed signals were compared before playback. [Cinema measurements](protocol/research/findings.md) were within 0.01 dB of the target at each of ten test frequencies. The automated sample test uses a wider 0.15 dB tolerance.
- [Windows tests](windows/VERIFICATION.md) passed 69 of 69. The offscreen suite used fixtures for the OPPO and unfamiliar-device screens. It checks the UI, protocol and mocked audio routing. The portable build also passed its offline startup check.

## Release and upgrade

The APK is version 1.4.0 (code 5) for dev.encopod, min SDK 29, target 35. It is 2,936,722 bytes with SHA-256 `022622fd697cee5b8a3e0c629a1ca419978aa06758257ea6bba4f6f4d42372c9`. The v2 signature matches the original certificate (SHA-256 `2c51de8ab14d4607e4dd0414a3d8d22caeeee1f7d731cbf52030d16b3f3ddbac`). Package inspection found the player panel, tiles, widget and Bluetooth service, with no Internet permission, lab components, instrumentation runner or debug flag.

The signed 1.4 candidate upgraded the existing 1.3.0 installation on the API 35 emulator in place. The original install time was unchanged. Before and after the upgrade, the Cinema draft held exactly +3, +1, −1, +2, +1 and +2 dB at 62, 250, 1000, 4000, 8000 and 16000 Hz. I opened the phone equalizer and switched Compatibility EQ on, then restored both switches to off.

The initial 1.4 player panel used the system status icon colors even in Graphite. The final build shares the dashboard theme. I installed it over the candidate, rechecked the draft, opened the Android equalizer intent and inspected the 1080 × 2400 screen. In the status region a sampling grid found 501 bright samples vs zero before the fix. The background near the bottom edge fell from 230 to 5 on the red channel (0–255). This checks the appearance on that emulator only.

## What remains unverified

The 1.4 tests used offline data, simulated devices and an Android emulator. They involved no new writes to physical earbuds. The earlier 1.3 session established the values reported by OPPO firmware. The user subsequently heard the built-in profiles change the sound but heard no effect from custom EQ. Neither the earlier exchange nor the 1.4 tests prove that a physical DSP processes those gains. Player support on the Poco, HyperOS background policy, Bluetooth routing and individual models’ battery services still require physical confirmation. The in-app generated sample isolates the curve from the player. Driver parameter readback cannot prove that music passes through an effect.

The new Android pictures for the editor, tuning, playback options, player panel and welcome screen come from the upgraded emulator. Earlier connected OPPO pictures below document 1.3. Windows screenshots use sample data.

# Archived 1.3.0 verification

## Physical custom EQ

The paired OPPO Enco Buds3 Pro+ identified itself as product 06A010 on firmware 110.110.100. The complete custom EQ list had three records named “My EQ”, with slot IDs 7, 8 and 9. The previous ID filter dropped this valid list. Both companions now accept the observed IDs and require an actual current list entry before editing.

An authorized test on Windows used the paired Bluetooth Classic connection. The encoder was cross-checked against the Android command bytes. The first reading had Detail active. Immediately before the write the active selection was Original Sound. The three stored curves were unchanged. The requested final selection was Detail, so the test explicitly reselected slot 9.

| Slot | Stored name after test | Shape | 62 Hz | 250 Hz | 1 kHz | 4 kHz | 8 kHz | 16 kHz | Final state |
| --- | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| 7 | My EQ | Flat at −6 dB | −6 | −6 | −6 | −6 | −6 | −6 | Untouched |
| 8 | Cinema | Cinema | +3 | +1 | −1 | +2 | +1 | +2 | Saved |
| 9 | My EQ | Detail | −1 | 0 | 0 | +2 | +3 | +2 | Active |

The old Bass curve in slot 8 was +4, +2, 0, −1, 0, +1 dB. The **Bass** starter reproduces those six values. The **Cinema** update returned ID 8 and the subsequent EQ and slot-list reads both showed it selected. Resending the unchanged Detail record returned ID 9. A fresh connection confirmed all three final records, including slot names, frequencies, gains and the active flag. Only slot 8 changed content. No slots were deleted. There was no acoustic measurement.

## Android 15 and live readings

An Android 15 emulator ran the lab variant through a read-only relay on the paired Windows PC. Its UI showed both batteries at 30%, an unknown case level, ANC on, game mode off, two connected hosts, ten touch records, and all three custom presets. The Cinema screen showed all six saved gains. The dashboard, Enco Master EQ and diagnostics agreed on Detail in slot 9. The relay rejected hardware changes by design. The trace contained no setting writes.

The OS accepted a Quick chat tile and showed “1 min transparency” while the control link was available. No live tile action was sent to the buds. The original Quick Settings list was restored. The connection card was opened in preview, and the Graphite and Silver themes were inspected. The lab connection carried control data only. The physical Poco was not used.

The emulator's DynamicsProcessing driver returned all ten expected band cutoffs and gains and both channel trims on a private stereo session for Cinema, a different balance with a flat curve, then Cinema again. The shared Android effect also verified Cinema, Dialogue, Flat and Cinema in sequence. The tests did not play audio. A successful readback confirms the driver's settings. A particular player or phone can still bypass a shared effect. See [Android AudioEffect](https://developer.android.com/reference/android/media/audiofx/AudioEffect).

## Tests

- Android unit tests passed 91 of 91. They cover custom slot decoding, malformed or stale replies, name limits, EQ interpolation, clipped slider targets, driver mismatches and bypass, local backups, per-app assignments, inactive sessions, timer and charging signals, and seven-day history retention. A separate sweep covered 30,927 EQ edits across the three earbud groups and 428,415 across the phone's three groups. It checked the rounded level and that unrelated bands stayed fixed.
- Android 15 instrumentation tests passed 32 of 32 on the Enco_API_35 emulator. The emulator ran at 1080 × 2400 and 420 dpi with software graphics. Additional Compose tests constrained layouts to 320 dp and increased text scale to 1.25. Coverage includes the EQ graph, profile import and deletion, the replacement prompt and recovery after a rejected write, all Setup groups, Sound navigation, app selection, notifications, fit notes and unavailable states.
- The in-memory firmware test reproduced the three duplicate names and slot IDs. It confirmed that cancelling sends no write, slot 8 was the only replaced sound, the original was backed up locally and slot 9 could be activated without renaming it. The simulated chime needed confirmation and received a stop request. Notification controls were tested against this simulated session.
- The [Windows test record](windows/VERIFICATION.md) covers 51 passing tests, keyboard and pointer interactions, 350-pixel compact width, two separate EQ drafts, player safeguards and the packaged app. Ruff checks and formatting passed on the ten Windows Python files. The bundled executable's offline self-check, dependency check and archive integrity checks passed.

## Release build

The three Android lint reports for Debug, Lab and Release had zero errors. Each listed ten dependency update warnings and two informational suggestions for integer state used by the appearance selector. No dependency versions were changed during validation.

The release APK targets Android 15 (API 35) and supports API 29 or later. It uses package `dev.encopod`, version 1.3.0, code 4. The certificate matches the earlier release. The APK passed Android signature verification and ZIP integrity checks. The manifest contains the widget, action receiver, four tiles and connection service. Package inspection found no Internet permission, debugging flag, lab relay, test runner or host-test code.

- Signing certificate SHA-256 `2c51de8ab14d4607e4dd0414a3d8d22caeeee1f7d731cbf52030d16b3f3ddbac`
- APK SHA-256 `26bc65c42ee03e4cbc7db147142da4a4dc837e88bf2dd1322a8d5f27523f71f8`
- Size 2,887,422 bytes

An in-place install over the signed 1.2.0 APK kept the same first-install timestamp. The previous Cinema draft matched frequency by frequency before and after the upgrade. In the signed build a new local copy survived a process restart and the editor showed all six original levels. On the phone equalizer, A retained Cinema when B was Flat. The check finished on A with Flat saved and the phone effect off. The release used no hardware connection during these checks.

On this software-rendered emulator a cold restart took 1.53 s. The disconnected home screen submitted zero additional frames over an 8.6 s idle sample. Rendering still missed deadlines during interaction. Android flagged 36 of 71 frames in one sample spanning the editor, a scroll and a save dialog. A separate 56-frame trace showed a median 0.91 ms between starting input handling and queuing graphics synchronization. Most elapsed time occurred outside this interval. The emulator used SwiftShader on a memory-constrained PC. These measurements cannot predict the Poco's frame rate, startup time or battery use.

The screenshot guide uses emulator captures. Connected screens use real read-only measurements through the Windows relay. The editor and library were also exercised offline using the signed Android upgrade. Windows screenshots were rendered offscreen with captured reports and test fixtures. No microphone recordings, location history or Bluetooth addresses are bundled.

## Hardware checks from 1.1

These changes were tested in a previous session on the same model and firmware. A separate Windows connection confirmed the original settings after each test sequence.

| Control | Before | Temporary | Restored |
| --- | --- | --- | --- |
| Noise control | ANC | Off | ANC |
| Enco Master EQ | Original Sound | Bass Boost | Original Sound |
| Game mode | Off | On | Off |

These readings describe the earlier test. The final active setting after the 1.3 custom EQ test was Detail.

## What still depends on the physical Poco

Follow [the connection checklist](protocol/README.md) on the Poco X6 Neo 5G. Direct Bluetooth control, the HyperOS media route, overlay delivery, notifications after reboot, phone-mic audio and battery management can differ from Android's emulator. Profile switching depends on Android usage access. Automatic pause depends on the charging report or a disconnect, player behavior and the active media route. No ear removal sensor, seal measurement or network-based finding is assumed. No live Find chime was played.

## Reproduce the checks

On Windows the build uses JDK 17, Gradle 8.11.1, Kotlin 2.1.20 and Android SDK 35. The APK signer uses the existing user-protected key outside the project. The Android emulator, SDK and local signing material are excluded from the source archive.

From `android` run `gradlew.bat testDebugUnitTest lintDebug lintLab lintRelease`. For a faster UI check without an emulator, `gradlew.bat testDebugUnitTest -PhostUi` uses Robolectric at SDK 35. This optional run passed all 116 checks, including the same unit suite and 25 self-contained UI tests. Android Back dispatch, real installed packages, service timing, pending intents and audio driver behavior require the full Android test path. Run `gradlew.bat connectedDebugAndroidTest` with an Android 15 test emulator to include all 32 instrumented cases. The private effect test plays no sound. The shared effect test runs only on an idle emulator. Library tests write only to the debug app's private storage. The lab build and [temporary test relay](windows/lab_relay.py) are separate developer tools. The installed companion uses the paired Bluetooth transport.
