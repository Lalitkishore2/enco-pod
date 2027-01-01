# Contributing to Enco Pod

## Try your earbuds

Search existing issues for your model, then add your results or open a **Device report**. Reports from lesser-known brands are especially useful.

1. Pair normally and select the earbuds as the media output. Note the app version, OS and player.
2. Play a familiar track at a comfortable volume. Compare Flat with another preset on the same passage. Say which EQ you used and whether you heard a difference.
3. Record what the app showed separately from what you heard. A reported setting alone cannot confirm a change in playback. Mark anything you skipped as untested.

Leave stored earbud presets alone. A report needs no hardware writes, pairing resets or diagnostic captures. Omit addresses, serial numbers, personal device names, locations, recordings, raw logs and QR codes. EQ codes can contain profile names.

## Make a change

Keep each pull request focused. For a fix, include a test or short steps that reproduce the original behavior. Use synthetic examples and keep hardware commands limited to verified models and capabilities. Check the fallback for an unknown device. See the [compatibility notes](protocol/COMPATIBILITY.md).

Run the checks for the part you changed from the directory listed below.

| Area | Environment | Check |
| --- | --- | --- |
| `web/` | Node.js 20+ | `node --test check.cjs` |
| `android/` | JDK 17, Android SDK 36 | `./gradlew testDebugUnitTest lintDebug` or `.\gradlew.bat testDebugUnitTest lintDebug` in PowerShell |
| `ios/` | Xcode 16+ on macOS | Open `EncoPod.xcodeproj`, choose the EncoPod scheme and an iOS simulator, then run **Product → Test**. |
| `windows/` | Python 3.12 x64 with [dependencies installed](windows/README.md) | `python -m unittest -v` in the activated environment |

For Android UI changes, use an Android 15 emulator and run the Gradle task `connectedDebugAndroidTest`. For EQ transfer changes, check the same profile name and ten gains on both ends and confirm that cancelling an import leaves the previous curve intact.
