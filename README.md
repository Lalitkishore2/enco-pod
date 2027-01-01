<p align="center">
  <a href="https://enco-pod.sams-foods-a-0485.chatgpt.site/"><img src="website/share.jpg" alt="Enco Pod. Compare ten-band EQ presets on Bluetooth earbuds and share them by QR." width="100%"></a>
</p>

<h1 align="center">Enco Pod</h1>
<p align="center">
  <strong>Give your Bluetooth earbuds an equalizer, even if they came without an app.</strong>
</p>
<p align="center">
  <a href="https://enco-pod.sams-foods-a-0485.chatgpt.site/#lab"><strong>Try the sound lab</strong></a> &nbsp;·&nbsp;
  <a href="https://github.com/Lalitkishore2/enco-pod/releases/download/v0.1.6-beta/Enco-Pod.apk"><strong>Download Android</strong></a> &nbsp;·&nbsp;
  <a href="https://enco-pod.sams-foods-a-0485.chatgpt.site/player/"><strong>Open web player</strong></a> &nbsp;·&nbsp;
  <a href="https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta">0.1.6 beta</a>
</p>

## Hear the difference

1. Open the [sound lab](https://enco-pod.sams-foods-a-0485.chatgpt.site/#lab), choose a local track and press Play. Start at a comfortable volume.
2. Switch between **Flat**, **Deep bass** and **Dialogue** on the same passage. The ten points show exactly which bands change.
3. Choose **Copy preset link** to let someone else try the curve with their own music. Or open the [Cinema preset](https://enco-pod.sams-foods-a-0485.chatgpt.site/player/index.html#eq=EP1-9987657878-5.Q2luZW1h) and adjust it in the player. Changes require a tap on Apply.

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
| Any headphones that play browser audio | Compare A/B profiles, tune ten bands, save sounds and set a sleep timer for local tracks | [Web player](https://enco-pod.sams-foods-a-0485.chatgpt.site/player/) |
| Android 9+ with Bluetooth earbuds | Try phone EQ in compatible players, create app routines and see available battery readings | [Signed APK](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta) |
| OPPO Enco Buds3 Pro+ | Use noise controls, touch mapping, dual connection and Game mode when reported by the earbuds | [Model guide](protocol/README.md) |
| iPhone or iPad | Use the player in Safari. Native iOS 15+ source needs Xcode, signing and device testing | [iOS project](ios/) |
| Windows x64 | Build the tray companion for shortcuts, supported earbud controls and EQ export | [Windows project](windows/) |

**Unknown brand?** Start with the player. Audio processing works independently of a brand app. Android players can bypass audio effects. Switching ANC or writing onboard EQ requires model-specific firmware support. Enco Pod restricts its OPPO commands to the supported profile. [Compatibility details](protocol/COMPATIBILITY.md) · [My EQ sounds unchanged](GUIDE.md#if-the-music-sounds-unchanged)

## Install Android 0.1.6 beta

Download **Enco-Pod.apk** from [GitHub Releases](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta). This independent beta uses Android build 8 so it can upgrade earlier personal builds signed with the same key. Keep Play Protect enabled. If Android blocks the app or flags it as harmful, stop and use the [web player](https://enco-pod.sams-foods-a-0485.chatgpt.site/player/).

[File checksum](https://github.com/Lalitkishore2/enco-pod/releases/download/v0.1.6-beta/SHA256SUMS.txt) · [Signing certificate and permissions](SECURITY.md) · [Setup and listening guide](GUIDE.md) · [Test results and limitations](VERIFICATION.md)

## Run locally

- **Browser** — open [web/index.html](web/index.html) directly. The player is self-contained. Press **Choose audio** to select local files.
- **Website** — with Node.js 20 or newer, run `node website/build.mjs` from the repository root. Deploy the contents of `dist/` as static files. The build reuses the player’s preset definitions, profile encoder and audio graph.
- **Android** — install JDK 17 and Android SDK 35. In `android/`, run `./gradlew assembleDebug` or `.\gradlew.bat assembleDebug` on Windows. The debug build uses a separate app ID.

Run `node --test web/check.cjs website/check.cjs` for browser logic and site checks. See [Contributing](CONTRIBUTING.md) for platform-specific tests.

## Help someone with the same pair

[Report your earbuds](https://github.com/Lalitkishore2/enco-pod/issues/new?template=device-report.yml) with the model, OS, music player and what you heard. A report that an effect did nothing is useful too. Leave out addresses, serial numbers and personal device names.

[Report a bug](https://github.com/Lalitkishore2/enco-pod/issues/new?template=bug.yml) · [Release notes](CHANGELOG.md) · [Project design](DESIGN.md) · [Credits](THIRD_PARTY.md)

Original code is available under the [MIT license](LICENSE). Enco Pod is independent of OPPO and other device manufacturers.
