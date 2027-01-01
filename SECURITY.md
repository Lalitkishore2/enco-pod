# Security and privacy

## Installing Android builds

The direct Android APK is signed independently. Keep Play Protect enabled. If the package is blocked or flagged as harmful, stop installation and use the browser player while the warning is investigated. The APK checksum verifies download integrity. A signature identifies the signer. Neither establishes a Google safety verdict.

The release signer’s SHA-256 fingerprint is `2c51de8ab14d4607e4dd0414a3d8d22caeeee1f7d731cbf52030d16b3f3ddbac`. To inspect a downloaded package, use the Android SDK build tools.

```sh
apksigner verify --verbose --print-certs Enco-Pod.apk
```

## Handling data

Read the [Android privacy policy](https://lalitkishore2.github.io/enco-pod/privacy/) or open Setup → Privacy policy in build 9 and later. Public GitHub reports are visible to anyone.

- Keep release keys, pairing details, raw Bluetooth traces, personal device names, locations, media files and unredacted logs out of public reports.
- The direct Android app uses optional permissions for features such as the microphone, overlays, location and usage access. Enable only the features you need. Build 15 adds Internet access to check the release filename on GitHub Pages. Disable automatic checks in Setup → App updates. You choose when to download and Android handles installation. The direct app has no notification reader or package installation permission. The offline Play bundle omits the updater and Internet permission. Debug and lab builds are for development only.
- The website reads selected audio locally. The browser can remember sound preferences. Profile codes encode a readable label and ten gains. Avoid sensitive labels. The check digit catches typing errors and offers no proof of authorship.
- Review imported curves before applying them. Keep playback at a comfortable level when comparing profiles.

## Reporting

Use the repository's **Security** tab to report a vulnerability privately when available. Otherwise open a minimal issue requesting a private contact channel. Keep technical details, reproduction steps and personal information out of public issues until a fix is ready.
