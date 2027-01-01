# Enco Pod 0.1.6 beta for iPhone and iPad

This folder contains the native SwiftUI project for iOS and iPadOS 15 or later. It targets both device families. The project uses Apple frameworks and has no package dependencies. This is source for Xcode. The Windows build host has no Apple SDK, so Swift compilation, XCTest, signing and device playback are unverified.

For immediate use without Xcode, open the [web player](https://enco-pod.sams-foods-a-0485.chatgpt.site/player/) in Safari. It can play local files and apply equalization. The web player does not request Bluetooth access.

## Native build

1. Open **EncoPod.xcodeproj** in Xcode 16 or newer on a Mac with an iOS SDK. Select the **EncoPod** scheme and an iPhone or iPad simulator. Run Product → Test to run the included logic tests, then Product → Run.
2. For hardware, choose an Apple development team in Signing & Capabilities and set an available bundle identifier on the app and test targets. Connect and select the device. Follow [Apple’s run instructions](https://developer.apple.com/documentation/xcode/running-your-app-on-simulated-or-physical-devices). Xcode must provision the app for that device.
3. To check compilation and bundle resources without device signing, run this in the directory containing the project.

```sh
xcodebuild -project EncoPod.xcodeproj -scheme EncoPod -configuration Debug -destination 'generic/platform=iOS Simulator' build-for-testing
```

## Listen

Pair the earbuds in Settings → Bluetooth. Choose an output in Control Center or use the route picker. Check the name and volume before starting. Bluetooth stereo and USB can also describe speakers. The player accepts a single Bluetooth, wired headphone or USB output. It stops when the route changes. Apple documents the [route change notifications](https://developer.apple.com/documentation/avfaudio/avaudiosession/routechangenotification) used by the app.

Use **Open audio file** for a file you own in Files. The app uses a temporary local copy, releases the file provider when the copy finishes and removes the temporary copy when the track is released. A cloud file provider may first download the item. Use a supported, unprotected mono or stereo file. Playback uses [AVAudioUnitEQ](https://developer.apple.com/documentation/avfaudio/avaudiouniteq) in the app's own audio graph. It does not intercept calls, streaming apps or system audio.

Open **Sound** to compare A and B. Both slots, the bypass switch and up to 30 profiles stay on this device. Easy adjusts groups of frequencies. Fine tune edits each band by ±6 dB. Boosts lower the input to leave headroom. **Play flat** and **Play curve** pause the track for the same one-second comparison signal. Tap Play to resume. A timer stops this player only.

## Share or import EQ

Open **Sound → Share or import EQ**. The Share tab shows the current ten-band curve as a QR code and displays a short manual code. The QR and **Copy code** include the profile name if it fits the shared format. The short code contains gains only. Anyone with the QR can read its contents. The code contains no link, account or earbud identifier.

On the receiving device, pick A or B before opening **Import**. Use **Photograph QR**, **Choose photo** for a screenshot, or paste the text and choose **Preview code**. Check the name, graph and gains. Tap **Use in A** or **Use in B** to replace that draft. Close the sheet to cancel. This leaves the other draft, named library and equalizer switch unchanged. To keep a named copy, use **My profiles** afterward.

Only the camera option asks for camera access. The system photo picker gives the app the selected image. Apple’s [QR generator](https://developer.apple.com/documentation/coreimage/cifilter-swift.class/qrcodegenerator%28%29) and [Vision barcode reader](https://developer.apple.com/documentation/vision/vndetectbarcodesrequest) work locally. A photo stored in iCloud may need to download first.

The Cinema example is `EP1-9987657878-5.Q2luZW1h`. It should preview +3, +3, +2, +1, 0, −1, +1, +2, +1 and +2 dB from 31 Hz through 16 kHz. The check digit detects mistakes in the ten gains. It does not authenticate the person sharing.

## Devices

**Check battery** starts a short, user-requested scan using [Core Bluetooth](https://developer.apple.com/documentation/corebluetooth/cbcentralmanager). It filters for the [standard Bluetooth Battery Service](https://www.bluetooth.com/specifications/specs/battery-service-1-1/) and reads one available level from the accessory you select. The short label is part of a local Bluetooth identifier. Nearby devices can have identical names and may be unrelated to your audio output. A scan never sends vendor commands. It stops on dismissal, timeout or backgrounding. There is no microphone, location or background Bluetooth permission.

iOS controls Bluetooth pairing. Apple’s [External Accessory framework](https://developer.apple.com/documentation/externalaccessory) requires a supported accessory protocol. This build has no OPPO control link on iOS. ANC, gestures, ring commands, separate ear and case levels, onboard EQ and firmware remain with supported accessory controls. Nothing in this project writes to earbud memory.

## Validation

The shared test scheme covers allowed outputs, gain sanitization, independent drafts, grouped adjustments, local profiles, battery bytes, transfer examples, malformed codes and the QR image round trip. `python validate.py` is an optional structural check for hosts with the Python packages `pbxproj`, `tree-sitter` and `tree-sitter-swift`. With the full source tree, it checks the Android and iOS release versions and compares ten presets across iOS, Android and web. It is separate from the Xcode tests.

Before distribution, try both transfer directions with Android or the browser, including a screenshot, a photograph, a malformed code, cancellation and camera access denied. Check that only the confirmed A/B draft changes.

On hardware, check Bluetooth consent denied and allowed, an accessory without a readable service, two accessories with the same name, route changes during playback, lock-screen playback, interruptions, a sleep timer, playback at a low level, and split-screen layout on iPad. Record the actual behavior before distributing a signed build.
