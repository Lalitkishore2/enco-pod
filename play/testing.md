# Compatibility and release testing

The app uses Android media effects. Success in a driver readback means the settings were accepted. Audibility still depends on the player, firmware, audio path and listening conditions. No test below certifies every Bluetooth model.

## Build 9 evidence

| Check | Observed result |
| --- | --- |
| Android logic | 122 unit tests passed. Coverage includes 200 combinations of ten presets, five simulated driver layouts (2, 3, 5, 10 and 32 bands) and four cut limits. An unsupported 31 Hz peak no longer flattens the three available bands in the regression case. |
| Routing | Simulated A2DP and LE headset handover, duplicate names, hidden addresses, mirrored and competing wired, USB and other routes. Generic names including TWS, AirPods, Galaxy Buds and Sony are test inputs only. They do not unlock OPPO controls. |
| Android 9 | Three Robolectric tests passed, including the external equalizer panel. This is a host simulation. |
| Android 15 | All 44 instrumented tests passed on the x86-64 emulator after isolating saved test curves and dismissing a frozen system launcher. A signed in-place upgrade from build 8 to 9 kept the installation timestamp. Back dismissed the connection card. The offline policy opened from Setup. |
| Android 16 | All 44 instrumented tests passed on an x86-64 emulator. A fresh install of the bundletool-generated test splits launched with Nearby Devices ungranted. Setup → Privacy policy, Sound and the Cinema curve were checked, including a 720 × 1600 display with 130% text. The locally generated test splits used a debug signer. |
| Android effects | On Android 15 and 16, the five-band effect returned the requested mapped values for all ten presets at 44.1 and 48 kHz. Other checks covered private stereo curves, an announced session and changes on the shared effect. Audio tracks were silent. |
| Web audio and website | 15 checks passed. A local offline audio graph measured different bass and voice responses at 44.1 and 48 kHz. Bypass measured 0.00 dB relative change. The public policy text matches the offline app. |
| Release package | Both Android lint variants finished with no errors and ten dependency version warnings each. bundletool 1.18.3 validated the signed App Bundle. Ten API 28–36 delivery configurations produced aligned splits across arm64-v8a, armeabi-v7a, x86 and x86_64. The packaged native library has 16 KB load alignment on each ABI. |

Play delivery, pre-launch reports, OEM firmware and physical outputs remain unverified. Only simulated firmware was used for preset writes. No changes were made to a physical pair during these checks.

## Repeatable checks

1. From `android/` run `gradlew.bat testDebugUnitTest lintDebug lintRelease`, followed by `gradlew.bat -PhostUi testDebugUnitTest --tests "*Android9*"`. Use `./gradlew` outside Windows.
2. Use a dedicated test emulator with no media playing. Run `gradlew.bat connectedDebugAndroidTest`. Repeat to check saved state. The app's debug ID differs from release. Use a test environment. The suite changes debug app preferences and the shared effect check is restricted to emulators.
3. From the project root run `node --test web/check.cjs web/check-audio.cjs website/check.cjs`. The optional offline audio test uses `node-web-audio-api@2.3.0` on Node.js. The website itself needs no installed packages.
4. Build the signed package and run [the bundle verification](README.md). On a test device verify an upgrade from build 8 and a clean bundle installation on separate devices. Check the installed version, saved drafts, back navigation, privacy access and denied permissions.

## Before production

Fill these rows with actual device and player results. Avoid private Bluetooth names, addresses, precise places and listening histories. Use the same song and a comfortable, fixed volume for comparisons. Start without other equalizers or spatial effects and repeat with the phone's normal processing enabled.

| Hardware or situation | What to check | Physical result |
| --- | --- | --- |
| POCO X6 Neo 5G, Android 15, HyperOS 3 and Enco Buds3 Pro+ | Reconnect off and on, battery and case readback, notification controls, card, tile, manual disconnect, lock screen and battery restrictions | Pending |
| Enco Buds3 Pro+ with a full preset library | Compare stock and custom EQ separately, confirm the slot before saving, disconnect, read back and restore the active choice. Get permission before overwriting any preset. | Pending |
| Generic A2DP earbuds and Bluetooth headphones from different brands | Confirm phone EQ, player panel, restoration after calls, no OPPO-only controls, correct device selection with duplicate names | Pending |
| LE Audio headset on Android 13+ and dual transport earbuds | Check a single active endpoint, handover, another nearby connected pair and disconnection. Do not continue microphone playback to another device. | Pending |
| A2DP speaker, wired, USB, cast and mirrored outputs | Test supported media processing separately. Ambiguous or unmatched routes must not receive earbud-specific actions. Check no microphone or finding tone leaks. | Pending |
| Phone without Bluetooth, revoked permissions or unavailable effects | Open offline setup, deny optional access, confirm honest status messages and safe recovery after reconnect | Pending |
| Foldable or tablet, large fonts and TalkBack | Check navigation, orientation, contrast, scroll reachability, meaningful labels, focus and controls at large text sizes | Pending |

For **each** output compare a local player with EQ session support, a streaming player, browser playback and a player using audio offload if available. Try Flat, Deep bass, Dialogue, a custom low-frequency cut and a custom midrange cut. Use existing A/B slots only with consent. Check a single player, two players, then stop and reopen playback. Record whether Android reports session processing, a shared effect, a lower-band compatibility effect, a conflict or bypass. Separate effect readback from audible results. If every band maps to one level, broaden the curve. A player that bypasses processing needs its own supported effect path.

With permission, test foreground service start, notification Stop, headset removal, denied and revoked access, calls, screen locking and process restart. Keep earbuds out of ears during finding tests. Confirm saved location deletion, that scanning ends, and that turning off app routines stops usage checks. Record only authorized test sessions for the [Console declarations](policy.md).
