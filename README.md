<p align="center">
  <a href="https://lalitkishore2.github.io/enco-pod/"><img src="website/share.jpg" alt="Enco Pod. Compare ten-band EQ presets on Bluetooth earbuds and share them by QR." width="100%"></a>
</p>

<h1 align="center">Enco Pod</h1>
<p align="center">
  <strong>Give your Bluetooth earbuds or headphones an equalizer, even if they came without an app.</strong>
</p>
<p align="center">
  <a href="https://lalitkishore2.github.io/enco-pod/#lab"><strong>Try the sound lab</strong></a> &nbsp;·&nbsp;
  <a href="https://lalitkishore2.github.io/enco-pod/Enco-Pod-0.1.6-beta-21.apk"><strong>Download Android APK</strong></a> &nbsp;·&nbsp;
  <a href="https://lalitkishore2.github.io/enco-pod/#models"><strong>Browse models</strong></a> &nbsp;·&nbsp;
  <a href="https://lalitkishore2.github.io/enco-pod/player/"><strong>Open web player</strong></a> &nbsp;·&nbsp;
  <a href="https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.21">0.1.6 beta</a>
</p>

## Hear the difference

1. Open the [sound lab](https://lalitkishore2.github.io/enco-pod/#lab), choose a local track and press Play. Start at a comfortable volume.
2. Switch between **Flat**, **Deep bass** and **Dialogue** on the same passage. The ten points show exactly which bands change.
3. Choose **Copy preset link** to let someone else try the curve with their own music. Or open the [Cinema preset](https://lalitkishore2.github.io/enco-pod/player/index.html#eq=EP1-9987657878-5.Q2luZW1h) and adjust it in the player. Changes require a tap on Apply.

The audio stays on your device. An EQ link carries a name and ten gains. You can also share your own settings by QR between Android and the web player.

<p align="center">
  <img src="preview/PhoneEasy.png" width="27%" alt="Android equalizer with the Cinema profile">
  &nbsp;&nbsp;
  <img src="preview/ShareEQ.png" width="27%" alt="Share a profile by QR or short code">
  &nbsp;&nbsp;
  <img src="preview/ImportEQ.png" width="27%" alt="Preview the ten Cinema band gains before applying">
</p>

## Will it work with my earbuds?

| What you have | What you can do | Start here |
| --- | --- | --- |
| Earbuds, headphones or speakers using browser audio | Find by sound, check compatible Bluetooth batteries, save a mix, compare ten-band EQ, adjust balance and mono, or set a sleep timer | [Web player](https://lalitkishore2.github.io/enco-pod/player/) |
| Android 9+ with Bluetooth earbuds, headphones or speakers | Play a Find sound, check reported battery levels and save EQ, balance, volume and playback settings per device | [Signed APK, build 21](https://lalitkishore2.github.io/enco-pod/Enco-Pod-0.1.6-beta-21.apk) |
| Skullcandy Sesh ANC, Sesh ANC Active or Push ANC Active | Check noise, Game mode and existing earbud EQ presets. Physical reads on one Sesh ANC, simulated changes | [How the check works](protocol/COMPATIBILITY.md#skullcandy-beta) |
| Selected realme, soundcore, HONOR, EarFun, Galaxy Buds, boAt, Sony, Bose, Huawei, Nothing, CMF, OnePlus and OPPO headsets | Check battery and model-specific controls. The Android beta only displays settings the device reports | [Compatibility table](protocol/COMPATIBILITY.md#android-hardware-controls) · [Research notes](protocol/APPS.md) |
| OPPO Enco Buds3 Pro+ | Use noise controls, touch mapping, dual connection and Game mode when reported by the earbuds | [Model guide](protocol/README.md) |
| iPhone or iPad | Use the player in Safari. Native iOS 15+ source needs Xcode, signing and device testing | [iOS project](ios/) |
| Windows x64 | Build the tray companion for shortcuts, supported earbud controls and EQ export | [Windows project](windows/) |

**Unknown brand?** Select your pair under [**Buds**](preview/DeviceProfile.png) and tap a preset to start. You can edit its settings during a call. Android applies phone EQ to compatible media playback. Some players can bypass audio effects. ANC and onboard EQ require a compatible hardware protocol. [Compatibility details](protocol/COMPATIBILITY.md) · [My EQ sounds unchanged](GUIDE.md#if-the-music-sounds-unchanged)

## Install Android 0.1.6 beta

Build 21 includes the [model directory](https://lalitkishore2.github.io/enco-pod/#models) offline under **Setup → Browse models**. Search 636 names and aliases across 47 brands. Choose a paired device to open its controls, or check what a model might support before pairing.

Graphite, Silver and the system theme share a [layout for earbuds and headphones](GUIDE.md#reading-your-device-screen). **Setup → Diagnostics** lists the built-in settings that responded this session. The app reads each setting back after a change. You can also [track a possible nearby signal](GUIDE.md#nearby-signal) separately from verified readings.

On first launch, choose Nearby devices, battery notifications and update preferences. Revisit **Setup → Permissions** anytime. The direct APK can install future updates from **Setup → App updates**. Android 12+ can also update Enco Pod while idle on an unmetered network after you grant install access. [Privacy policy](https://lalitkishore2.github.io/enco-pod/privacy/)

For playback and EQ with no APK, [open the web player](https://lalitkishore2.github.io/enco-pod/player/) or [add it to your home screen](https://lalitkishore2.github.io/enco-pod/#webapp).

For native controls, review the [Android installation guide](https://lalitkishore2.github.io/enco-pod/#install) before downloading **Enco-Pod-0.1.6-beta-21.apk** from [GitHub Releases](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.21). Chrome can warn about the download. Play Protect may separately ask to scan an unfamiliar app. Keep protection enabled. If Google blocks it or reports harm, stop. If you have an earlier signed beta, choose **Update** to keep your settings.

[File checksum](https://github.com/Lalitkishore2/enco-pod/releases/download/v0.1.6-beta.21/SHA256SUMS.txt) · [Signing certificate and permissions](SECURITY.md) · [Setup and listening guide](GUIDE.md) · [Test results and limitations](VERIFICATION.md)

The [Android privacy policy](https://lalitkishore2.github.io/enco-pod/privacy/) is also available offline in Setup starting with build 9. The APK is free and distributed outside Google Play.

## Run locally

- **Browser** — open [web/index.html](web/index.html) directly. The player is self-contained. Press **Choose audio** to select local files.
- **Website** — with Node.js 20 or newer, run `node website/build.mjs` from the repository root. By default the APK links go to GitHub Releases. To serve the APK directly, put the signed file in `release/Android-build-21/` and run `node website/build.mjs --bundle`. The build checks its SHA-256 and adds a GitHub mirror link. Deploy the contents of `dist/` as static files. The build reuses the player’s preset definitions, profile encoder and audio graph.
- **Android** — install JDK 17 and Android SDK 36. In `android/`, run `./gradlew assembleDebug` or `.\gradlew.bat assembleDebug` on Windows. The debug build uses a separate app ID.

Run `node --test web/check.cjs website/check.cjs` for browser logic and site checks. See [Contributing](CONTRIBUTING.md) for platform-specific tests.

## Help someone with the same pair

[Report your earbuds](https://github.com/Lalitkishore2/enco-pod/issues/new?template=device-report.yml) with the model, OS, music player and what you heard. A report that an effect did nothing is useful too. Leave out addresses, serial numbers and personal device names.

[Report a bug](https://github.com/Lalitkishore2/enco-pod/issues/new?template=bug.yml) · [Release notes](CHANGELOG.md) · [Project design](DESIGN.md) · [Credits](THIRD_PARTY.md)

Original code is available under the [MIT license](LICENSE). Enco Pod is independent of OPPO and other device manufacturers.
