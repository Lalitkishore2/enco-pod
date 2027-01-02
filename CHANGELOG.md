# Release notes

## 0.1.6 beta · Android build 21

- [Install the signed update](https://lalitkishore2.github.io/enco-pod/Enco-Pod-0.1.6-beta-21.apk) over your current version. Build 20 and earlier still need the Downloads step for this upgrade.
- Choose Nearby devices, battery notifications and update preferences when Enco Pod opens. **Continue** works without permissions. Use **Setup → Permissions** to review your choices.
- Use **Setup → App updates** for direct updates. The app checks the file hash, package, version and signing certificate before handing the update to Android. Android can still ask for confirmation.
- On Android 12 and newer, enable **Auto-update** to install future builds on an idle phone with an unmetered network. Android requires your approval for Enco Pod as an install source. Turning off automatic checks also stops scheduled installs.
- The separate offline Play bundle omits the web updater and its permissions.

## 0.1.6 beta · Android build 20

- [Download the signed update](https://lalitkishore2.github.io/enco-pod/Enco-Pod-0.1.6-beta-20.apk) or open **Setup → App updates → Check now**.
- The device switcher, noise and touch controls, equalizers, Find and Setup use shared styling across Graphite, Silver and the system theme. Longer labels wrap for larger text.
- The dashboard, directory and connection card share illustrations for earbuds, headphones, neckbands and speakers. The preview remembers the selected device even while disconnected.
- Open **Sound → Tuning → Built-in settings** on compatible models to recheck the device’s own controls. The app keeps the last confirmed choices visible while it waits for a change to take effect.
- The Enco battery indicators now work with other brands. They show reported sides, charging and case levels or a combined device reading. Missed refreshes are labeled. A nearby candidate alone cannot change a paired device's readings.
- Built-in controls preserve each device's option names and order. **Setup → Diagnostics** lists the settings that answered this session. The 636-name directory includes aliases and models with phone-only controls.

## 0.1.6 beta · Android build 19

- [Download the signed update](https://lalitkishore2.github.io/enco-pod/Enco-Pod-0.1.6-beta-19.apk) or open **Setup → App updates → Check now**. Choose **Update** to keep your settings.
- **Setup → Browse models** works offline. Search 636 names and aliases across 47 brands, filter by device type or available controls, and open a paired device directly.
- Eight more Sony headphones can check for factory EQ presets. Four more boAt models can check for dual connection, with noise control and spatial audio on three. Each control requires a compatible reply. [See the models and test limits](protocol/research/SETTINGS-19.md).
- Headphones, neckbands and speakers skip earbud case instructions. Models without a supported device protocol keep phone-based controls, including EQ in compatible players and Find by sound on the active output.

## 0.1.6 beta · Android build 18

- [Download the signed update](https://lalitkishore2.github.io/enco-pod/Enco-Pod-0.1.6-beta-18.apk) or use **Setup → App updates → Check now**. Choose **Update** to keep your settings.
- Added [Android device profiles](protocol/research/SETTINGS-18.md) for selected realme, soundcore, HONOR and EarFun models. Depending on the reply, **Buds** can show battery levels, listening modes, EQ presets, Game mode, dual connection, wear detection and other device settings. Each change requires a matching current setting and a fresh read to confirm it.
- Added a [model search](https://lalitkishore2.github.io/enco-pod/#compatibility) with 341 names including aliases, battery-only models and devices using phone tools. It runs locally in your browser. Use it to see which controls are worth checking.
- Added model-specific gestures, support pages and Android companion links. realme devices now point to realme Link. A missing battery reply no longer consumes the entire settings timeout on HONOR and Huawei.
- [Verification details](VERIFICATION.md) distinguish simulated and on-device checks. No new Android permissions. No Play Store submission.

## 0.1.6 beta · Android build 17

- [Download the signed update](https://lalitkishore2.github.io/enco-pod/Enco-Pod-0.1.6-beta-17.apk) or choose **Setup → App updates → Check now**. Install over your earlier signed beta to keep your preferences.
- Fixed settings detection for **OnePlus Nord Buds 3r** and **Nord Buds 4** on recognized firmware that skips a model query. In **Buds**, look for Earbud EQ, Game mode, dual connection and 3D audio. Nord Buds 4 can also report noise control, in-ear detection and BassWave.
- A missing noise reply no longer prevents the other OnePlus settings from loading. Each change requires a fresh device reading and a check of the resulting value. A refused change leaves unrelated controls available.
- Sesh ANC loads controls before checking battery. Manual refresh can skip the separate battery request on supported Huawei, Nothing, CMF, Sony and Bose models. Battery-only profiles skip the settings panel.
- See [what each model supports](protocol/COMPATIBILITY.md#android-hardware-controls) and [how this build was tested](VERIFICATION.md). Hardware settings depend on the replies from your firmware.

## 0.1.6 beta · Android build 16

- [Update your existing installation](https://lalitkishore2.github.io/enco-pod/Enco-Pod-0.1.6-beta-16.apk) or use **Setup → App updates** from build 15. On Samsung phones that block external installers, the [web player](https://lalitkishore2.github.io/enco-pod/player/) works without an APK.
- The Buds tab checks compatible headsets for settings while they are selected for media. Only controls reported by the device appear. Added boAt profiles, a battery-only fallback for OnePlus Nord Buds 4 and support for basic Galaxy Buds status.
- **Scan for battery** checks Fast Pair and AirPods broadcasts. Nearby search also looks for devices using private Bluetooth addresses. Possible matches stay separate from the selected pair.
- Open model-specific companion apps or support from the Buds tab. Uniform OPPO EQ slots now include a **Try Deep bass on phone** option that leaves every saved earbud preset intact.
- See [device limits](protocol/COMPATIBILITY.md#android-hardware-controls) and [test coverage](VERIFICATION.md). New profiles are beta and still need physical testing across firmware variants.

## 0.1.6 beta · Android build 15

- [Install the signed APK](https://lalitkishore2.github.io/enco-pod/Enco-Pod-0.1.6-beta-15.apk) over your previous beta. For later builds, **Setup → App updates** checks GitHub Pages daily when you open the app. You can switch this off or check manually. Downloads and installation require your action.
- Choose **Use on phone** beside a saved OPPO curve, including the active one. **Also use Phone EQ** can copy a confirmed save into the current A or B curve with Undo. The buds can report a slot as active even if you hear little difference.
- Phone EQ listens for player sessions while enabled, checks the bands on playback and retries a reset effect once. **Reapply EQ** reconnects the effect when you switch players. Some outputs bypass Android effects.
- **Find → Search nearby** checks for a connected signal, Bluetooth advertisements and eligible Classic discovery. Only readings for the selected device count. **Open HeyMelody** only appears for supported OPPO or OnePlus selections.

## 0.1.6 beta · Android build 14

- [Download the signed update](https://lalitkishore2.github.io/enco-pod/Enco-Pod-0.1.6-beta-14.apk) directly from the website. [GitHub Releases](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.14) has the same file.
- Open Buds for automatic battery checks, manual refresh and reported left, right and case levels on supported devices. Android can also report changes for Classic headsets. Some devices keep their levels private.
- Select a Bluetooth device for music, remove headphones first and use **Find → Play find sound** for six seconds of chirps on connected earbuds, headphones and speakers. The existing OPPO chime remains available on supported models.
- The [web player](https://lalitkishore2.github.io/enco-pod/player/) adds left, right and stereo Find sounds, Bluetooth battery checks in supported browsers, named mixes, balance, mono, volume, longer sleep timers, headset controls and offline reopening. Confirm the browser’s output before playing a sound.

## 0.1.6 beta · Android build 13

The [free APK](https://github.com/Lalitkishore2/enco-pod/releases/download/v0.1.6-beta.13/Enco-Pod-0.1.6-beta-13.apk) adds model-specific checks to the Buds tab.

- On Sesh ANC, check existing EQ presets alongside Game mode and noise control. The app reads the preset groups before offering a change and leaves custom curves intact.
- Check selected Galaxy Buds, Sony, Bose, OnePlus, OPPO, Nothing, CMF and Huawei devices for battery and supported hardware settings. Bose tone controls use each returned band's range.
- The app checks the current route and existing value before changing a setting. A change requires a matching reply for confirmation. Shared EQ and playback tools remain available for other devices.
- [Compatibility](protocol/COMPATIBILITY.md#android-hardware-controls) describes each family. [Verification](VERIFICATION.md) distinguishes physical reads from simulated changes.

## 0.1.6 beta · Android build 12

The [signed update](https://github.com/Lalitkishore2/enco-pod/releases/download/v0.1.6-beta.12/Enco-Pod-0.1.6-beta-12.apk) keeps your existing mix on the current device.

- Each selected pair or speaker gets a separate phone EQ, balance, volume preferences, app assignments and playback settings. Named profiles remain available across devices.
- The Buds tab offers quick presets and playback settings, including while waiting for a media route or finishing a call.
- The experimental Skullcandy check can read noise and Game modes on responding Sesh ANC, Sesh ANC Active and Push ANC Active devices. Changes require a fresh reading and follow-up confirmation. The protocol was tested in simulation. See [hardware limits](protocol/COMPATIBILITY.md#skullcandy-beta).

## 0.1.6 beta · Android build 11

The [signed Android update](https://github.com/Lalitkishore2/enco-pod/releases/download/v0.1.6-beta.11/Enco-Pod-0.1.6-beta-11.apk) installs over build 10.

- Opening the picker now leaves an offline headset disconnected. The app ignores older connection requests and callbacks when you switch devices.
- Enco Pod refreshes the media route if Android still hides its address immediately after granting Nearby devices. It continues to require a matching address before enabling playback controls.
- If Android cannot provide a device name, audio output or home screen widget, the affected feature can stay unavailable while the app continues running.
- An unexpected app error with a device selected pauses automatic reconnect. **Setup → Diagnostics** lets you review, copy or clear one local error note. Tap **Retry connection** on the Buds tab when ready.

See [Bluetooth verification](VERIFICATION.md) for the Android 16 tests and limitations.

## 0.1.6 beta · Android build 10

The [signed update](https://github.com/Lalitkishore2/enco-pod/releases/download/v0.1.6-beta.10/Enco-Pod-0.1.6-beta-10.apk) installs over build 9.

- Android recognizes LE Audio speakers on supported media routes. Microphone forwarding and private playback require a recognized headset. Find also checks the OPPO product and chime capability.
- Windows can switch playback without changing microphone defaults. The Audio page refreshes if a device loses or regains its audio output while still connected over Bluetooth.
- The web player rejects incomplete or out-of-range custom curves. See the [verification notes](VERIFICATION.md) for the audio tests and limits.

## 0.1.6 beta · Android build 9

The [signed Android download](https://github.com/Lalitkishore2/enco-pod/releases/download/v0.1.6-beta.9/Enco-Pod-0.1.6-beta-9.apk) runs on Android 9 and later and targets Android 16. It updates build 8 in place.

- Compatibility EQ calculates headroom from the bands a driver can reproduce. The app warns when a non-flat curve maps to a single level.
- Repeated device names get distinct suffixes. Ambiguous or masked media routes no longer qualify as a selected output for listening tools.
- Automatic reconnect is opt-in for new installs. The privacy policy is available offline. Saving a last known location can use approximate access.

## 0.1.6 beta

This is the first public beta. Android build 8 follows personal build 7, labeled 1.6.0. The lower public version name starts a new beta series. The package ID and signer are unchanged.

- Compare five presets on a local track in the website sound lab. A shared link opens the profile preview in the web player.
- Use ten-band EQ, A/B comparison, saved profiles and QR transfer on Android and the web. The native iOS implementation is included as source.
- Pair Bluetooth audio devices without a vendor app. Onboard controls are restricted to the supported OPPO Enco Buds3 Pro+ profile.
- The direct Android build can post its own reminders. It has no Internet permission or cross-app notification listener.

### Before installing

Download the signed Android APK and checksum from this release. Keep Play Protect on and stop if it warns that the app is harmful or blocks installation. Use the browser player as an alternative for local files.

The web player adjusts its own playback. Some Android apps bypass phone EQ. A successful hardware readback does not prove that the earbuds process the curve. Native iOS requires a Mac, Xcode and signing. Windows is distributed as source. See the repository’s verification notes for the checks performed.
