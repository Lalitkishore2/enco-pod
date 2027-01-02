# Enco Pod user guide

Enco Pod is an independent earbud companion for phones, tablets and Windows. Bluetooth hardware and OS permissions determine which controls are available.

## Choose your device

| Device | Open | What runs here |
| --- | --- | --- |
| Android 9 or newer | [Enco-Pod-0.1.6-beta-21.apk](https://lalitkishore2.github.io/enco-pod/Enco-Pod-0.1.6-beta-21.apk) | Bluetooth audio controls, device selection, EQ in compatible players, local tools and the dedicated OPPO Enco Buds3 Pro+ controls |
| Phone, tablet or desktop browser | [Web player](https://lalitkishore2.github.io/enco-pod/player/) | Local playback, Find by sound, supported battery checks, ten-band EQ, saved mixes, balance, mono and sleep timer |
| iOS and iPadOS 15 or newer | [Native project and build instructions](ios/README.md) | Xcode source for local playback, routing, EQ and optional Bluetooth battery check. Needs Apple build and signing |
| Windows x64 | [Windows guide](windows/README.md) | Existing 1.4 companion with device selection, tray controls, shortcuts, preset editor and EQ export |

## Use the player on a phone

Open the [web player](https://lalitkishore2.github.io/enco-pod/player/). On iPhone you can use [Safari’s Add to Home Screen](https://support.apple.com/guide/iphone/bookmark-a-website-iph42ab2f3a7/ios). Choose the audio output in the system controls, then tap **Choose audio**. The page plays selected local files through Web Audio. Their contents and filenames stay local. Check the output before pressing Play since the browser can use speakers.

Compare **Deep bass** and **Dialogue** with A and B. **Easy** changes groups while **10 bands** lets you adjust them individually. EQ applies to this page. The browser cannot change other apps’ playback or operate ANC.

- **Output** lists speakers the browser permits. If your earbuds are missing, choose them in system media controls. Connecting a battery reader or recalling a mix leaves the output unchanged.
- **Find by sound** plays through this page’s output. Remove headphones, check the route and start at low volume. Select Left, Both or Right and confirm **Play sound**. Tap **Stop sound** to stop early. A browser can fall back to the built-in speaker. Mono devices may combine the channels.
- **Battery** opens a [Bluetooth device picker](https://developer.mozilla.org/en-US/docs/Web/API/Bluetooth/requestDevice) where supported. Select the intended device. It must expose a readable standard Battery Service. The selected name, available readings and a low-battery indication at 15% or below are local to this session. Refresh to retry or close to disconnect the reader. Multiple values have no assumed side or case label. When unavailable, use the system Bluetooth settings or the Android app.
- **Volume & balance** changes the player volume, left and right levels, and mono mix. **Saved devices** saves those controls and both EQ slots under a name on this browser. Choose a name to restore its mix. Only a profile name and EQ gains travel by QR.
- **Sleep** supports up to three hours and an extra ten minutes while running. Keep the player open. A suspended browser can delay a timer. Compatible browsers can also send queue commands from a headset or lock screen.

Open the website online once. Where [service workers](https://developer.mozilla.org/en-US/docs/Web/API/Service_Worker_API/Using_Service_Workers) are available the browser can reload the player offline until site data is cleared or evicted. The offline cache contains the player page, manifest and icons. Choose local music again each time. A standalone [HTML player](web/index.html) also works in browsers that support local HTML and Web Audio.

The same ten starting curves are available on Android, iOS and the web. Each app saves its own settings. There is no account-based profile sync.

## Move an EQ between devices

1. Select a ten-band sound on the sending device. On Android go to **Sound → Tuning → Share or import EQ**. The native iPhone project has **Sound → Share or import EQ**. In the [web player](https://lalitkishore2.github.io/enco-pod/player/) use **Share QR**. The [share screen](preview/ShareEQ.png) displays a QR and a shorter code.
2. On the receiving device choose A or B. Open **Import** or **Import QR** inside Enco Pod. Take a photo of the other screen, use a screenshot, or paste the copied code. Include the white margin around the QR. The short code under the image transfers just the gains. The QR and copied text also include a supported name.
3. Check the [profile preview](preview/ImportEQ.png) before confirming. Import replaces the selected draft. Android also enables phone EQ when you apply it. Save it to the local profile library separately if you want to keep it. It does not write to the earbuds or automatically replace a saved preset.

Only ten integer gains in the range −6 to +6 dB, a version, a check digit and an optional name travel with the code. Images are decoded locally. There are no audio files, addresses, device identifiers, permission settings or location history in the code. Anyone who sees the QR can read the name you chose. The check digit catches typing errors and does not identify the sender. The same gains can sound different depending on a phone's available filters, other effects and the earbuds.

## Android 0.1.6 beta

Install over Enco Pod 1.0, 1.1, 1.2, 1.3, 1.4, 1.5 or 1.6 to keep settings. The current Android build is 21. The app opens in Graphite by default. The bottom tabs move to the side on [wider displays](preview/Tablet15.png). Very short windows and enlarged text use compact icons where space permits. In **Setup** choose Graphite, Silver or System. With OPPO Enco Buds3 Pro+ connected, the Buds screen shows the currently reported battery, noise mode, EQ and connection count. Open **Touch controls** and choose the left or right ear. **Hold to cycle** applies to both. Tap the circular arrow to refresh all readings. While Enco Pod is visible, it also rechecks noise, game and EQ settings every ten seconds.

### Installation and Play Protect

For local files, EQ and QR sharing, open the [web player](https://lalitkishore2.github.io/enco-pod/player/) without installing an APK. In Chrome on Android, open the three-dot menu and choose [Add to Home screen](https://support.google.com/chrome/answer/9658361?co=GENIE.Platform%3DAndroid). The browser cannot control your earbuds or process audio from other apps.

The signed Android beta is distributed outside Google Play. Two different prompts can appear.

| Message | What to do |
| --- | --- |
| **File might be harmful** | Take the [Chrome download warning](https://support.google.com/chrome/answer/6261569) seriously. If unsure about the file or source, cancel and use the web player. |
| **App scan recommended** | [Play Protect](https://developers.google.com/android/play-protect/warning-dev-guidance) is requesting a check of an unfamiliar app. Choose **Scan app** to send it to Google for analysis, or **Don’t install app** to decline installation. |

Keep [Play Protect](https://support.google.com/googleplay/answer/2812853/) enabled. Stop if the app is blocked or flagged as harmful. The [signature and checksum](SECURITY.md) identify the tested download. They cannot establish Google's scan result. The direct beta has no notification listener and can post its own reminders.

## Reading your device screen

The three examples below show build 20 with simulated Bluetooth devices. The headphones report one battery level and an Ambient mode. The earbuds report two sides, a case and Transparency. The controls and values on your phone depend on the connected device.

| Nord Buds 4 · Graphite | Rockerz Plus 450 ANC · Graphite | Sound · Silver |
| --- | --- | --- |
| ![Nord Buds 4 with separate battery meters and earbud presets](preview/NordBuds20.png) | ![Rockerz Plus 450 ANC with one battery meter, Ambient and spatial audio](preview/Rockerz20.png) | ![Sound screen separating built-in settings and phone EQ](preview/Sound20.png) |

Use **Setup** to choose Graphite, Silver or the system theme. The Buds tab shows the readings your device supplies. A single **Device** percentage applies to the headset as a whole. A dash means a side has no reading. A lightning bolt indicates reported charging. **Last reported** marks a missed refresh during this connection.

After selecting the device for media, look above **Phone EQ** for built-in settings. Noise modes, preset names, gestures and switches depend on the model and firmware. During a change the last confirmed choices stay visible and the controls pause until the device responds. Refresh after changing a setting with the physical buttons.

On compatible models, **Sound → Tuning → Built-in settings** reopens these controls after a successful read. Enco Buds3 Pro+ has a dedicated **Enco Master EQ** instead. **Setup → Diagnostics** lists the settings that answered in this session.

Use **Setup → Connection → Preview connection card** to check the selected name, theme and available battery levels without enabling an overlay. An up arrow on the card means charging. The illustrations identify device categories. Find and the preview keep the selected name when disconnected.

## Start on Android

1. On your phone, download [Enco-Pod-0.1.6-beta-21.apk](https://lalitkishore2.github.io/enco-pod/Enco-Pod-0.1.6-beta-21.apk). Open it from Downloads and choose **Install** or **Update**. This APK is signed independently. It is not a Play Store release. Keep Android's security checks on.
2. Pair your earbuds, headphones or speaker in Android Bluetooth settings and choose them for media playback. For OPPO Enco Buds3 Pro+, keep the stock name and close HeyMelody or the Windows controller if hardware controls are missing.
3. Open Enco Pod. Allow **Nearby devices** to see your paired devices and **Battery notifications** for charge information. Tap **Continue** even if you skip either. **Setup → Permissions** opens this screen again. Choose **Choose audio device** or **Switch audio device**. An existing selection is kept, and the app can select a single matching OPPO pair automatically. Compare the last digits for identical names. Select the same device for media in Android.
4. Check **Setup → Diagnostics** for the firmware, product and readings. A dash means the buds did not report that level. Open the case with a bud in it, then tap **Refresh readings**. For an unresponsive control channel, end the session, close the other controller and retry. A contradictory model ID stops hardware changes.
5. Under **Setup → Connection**, allow notifications for ongoing battery status. From build 9 onward, enable **Connect automatically** here if you want a background session when your pair reconnects. This is off by default on new installs. Tap **Preview connection card** to see the card with the current readings, even before granting overlay access. The preview has no active mode controls. For automatic pop-ups, allow display over other apps and enable **Show connection card**. If reconnects are missed, open **Setup → Background access**. Settings names vary across builds. Open **Setup → Quick access** for the tiles and widget. If HyperOS hides the pin prompts, add tiles in Control center → Edit or long press your home screen to add a widget.

## Updating the Android app

If you have build 20 or earlier, install build 21 over it once. Choose **Update** to keep your profiles. After that, you can update inside the direct APK.

<img src="preview/Setup21.png" width="300" alt="Enco Pod setup in Silver with Nearby devices, battery notifications, automatic checks on and optional auto-update off">

1. In **Setup → App updates**, **Check automatically** checks GitHub Pages on open and reuses a successful check for 24 hours. **Check now** works even with automatic checks off.
2. On Android 12 and later, turn on **Auto-update** during setup or later. Android asks whether Enco Pod can install from this source. Choose this only if you trust Enco Pod, then return to the app. Android schedules updates while your phone is idle on an unmetered connection. It may defer work or ask for a confirmation.
3. For an immediate update, tap **Update to build …** and approve Android’s prompts. Enco Pod verifies the file before handing it to Android and clears its temporary copy. Open Enco Pod again after installation. No Downloads folder step is needed.
4. Turn off **Auto-update** to keep checks only. Turn off **Check automatically** to stop both. To revoke install access, use Android’s **Install unknown apps** settings for Enco Pod. Keep device protections enabled. If Android blocks the update, stop and use the web player.

### Look up earbuds and headphones offline

Open **Setup → Browse models**. Search by brand or model, or narrow the list by type and Android support. Expand a row for its feature list. Paired matches appear first.

Use **Open controls** to select a paired device. If two pairs share a model, check the Bluetooth name and the last digits of the address. For an unpaired device, choose **Bluetooth settings**. The Buds tab also accepts renamed or unlisted devices and has a **View model details** link for recognized models.

- **Phone controls** saves the mix and playback preferences by Bluetooth address. EQ needs a compatible music player. Find by sound requires the active media route.
- **Battery only** adds a model-specific battery check to the phone tools.
- **Device settings** adds checks for settings on the headset. The connected device must report a supported control before you can change it. For Sony EQ, select a factory preset in Sound Connect first if a custom curve is active. The app never rewrites a saved Sony curve.


If Samsung reports **Unknown app blocked**, [Auto Blocker](https://www.samsung.com/in/support/mobile-devices/protect-your-galaxy-device-with-the-new-auto-blocker-feature/) is enforcing the phone’s installation policy. The two APK links deliver the same file. Keep protection enabled and [use the web player](https://lalitkishore2.github.io/enco-pod/player/) for local files, EQ and Find by sound. The player cannot configure firmware or change system-wide playback.

## Battery and device controls

1. Select your device for music in Android, finish any call and open **Buds**. Enco Pod checks for supported settings and battery reports automatically. Close any other companion app if it is already using the device.
2. Open the lid near the phone. Try **Check battery** for a new reading from the paired device. **Scan for battery** starts a separate 25-second search when component levels are missing. A single reported percentage is for the device. An absent case reading stays unknown.
3. For **OnePlus Nord Buds 3r** or **Nord Buds 4**, try **Refresh earbud settings** on the Buds tab. Look for **Earbud EQ**, Game mode, Dual connection and 3D audio. Nord Buds 4 can also report noise control, in-ear detection and BassWave. Each control requires a live reading. The effect of 3D audio depends on the phone and player. Earbud EQ selects a preset on the buds. Phone EQ is a separate Android effect. If a change is unconfirmed, refresh to see the actual value. Use OnePlus Bluetooth settings or HeyMelody for features the buds do not report.
4. With **AirPods**, keep both buds in the open case and watch for approximate values. On supported **Noise Master Buds**, open Noise Audio from the device page for additional controls. **Galaxy Buds** and **boAt** hardware support depends on the [exact model and service](protocol/COMPATIBILITY.md#android-hardware-controls).

5. For **realme, soundcore, HONOR or EarFun**, [look up the original Bluetooth name](https://lalitkishore2.github.io/enco-pod/#models). Select it for music, close any other earbud app and open **Buds**. When available, a product ID or firmware number appears above the controls. For soundcore, the charge gauge may report steps instead of an exact percentage.
6. A confirmed change means Enco Pod read the requested value back. If a setting stays hidden, the device may have skipped the request or returned an unfamiliar value. Check the model shortcut under **More** for gestures, manufacturer settings or a support page. For a device without direct controls, use **Phone EQ** with a compatible player.

## Nearby signal

Choose the correct pair, turn on Bluetooth and Location, then open **Find → Search nearby**. Allow Nearby devices and precise location for this 25-second search. Keep the screen open. A rising reading may mean you are getting closer. A connection alone does not guarantee a reading.

For a disconnected accessory, open its case or make it discoverable, pause playback and finish any call before searching. Bluetooth can advertise a private address. Hold the case near the phone and move it away again. Tap a possible match to track how the signal changes. A similar device can belong to someone else, so unverified readings stay separate from your pair and disappear when you stop. For a connected device, take off both earbuds, check the Android media output and use **Play find sound** instead.

## If the app closes when selecting a device

Install build 11 or later over your current signed beta. Open the app again. If the connection has paused, go to **Setup → Diagnostics** before retrying. **Last app error** shows the most recent captured exception type and code locations. **Copy diagnostics** copies the report, including that note, for you to review and share if you choose. **Clear error** removes the note. The note is available only for errors captured by build 11 or later. Android can also stop an app without an exception.

Select the device for media in Android, return to **Buds** and tap **Retry connection**. You can also switch to another paired device. No app data reset is needed.

## If the music sounds unchanged

Check the shape of the EQ first. A six-band curve with every slider at +6 dB or every slider at −6 dB keeps the same bass-to-treble balance. A name like “Bass” can also stay on a preset after someone changes the sliders. **Try Deep bass on phone** gives you a shaped curve to compare on compatible players. This changes the active phone curve with Undo and leaves the earbud slots alone.

1. Confirm that Android is playing through the selected Bluetooth pair. Under **Sound → Tuning**, enable **10-band equalizer**, set **A** to **Dialogue** and **B** to **Deep bass**, then alternate during the same passage at a comfortable volume. Use contrasting presets before comparing small changes.
2. **Player EQ** means a cooperating player’s session accepted the curve. **Shared EQ** means the Android output effect accepted it. A player may bypass it. Reopen the player after connecting. If the player offers an equalizer chooser, pick Enco Pod and tap [Use with this player](preview/PlayerPanel.png) once connected.
3. Open [Playback options](preview/PlaybackOptions.png) under the graph. Try **Compatibility EQ**. This maps the curve to Android’s available equalizer bands. The number of bands varies and several small edits can become the same value. Independent balance and Sound Match pause in this mode. You can also turn off **Prefer player sessions** to try the shared effect alone. Use **Reapply EQ** to retry the current settings.
4. In [Custom EQ](preview/CustomEQ.png), enable **Preview on phone** to hear draft changes in a compatible player. Use **Use phone EQ** to persist the current curve. **My curves** only stores a copy. **Play flat** and **Play curve** play a one-second locally generated comparison through a confirmed Bluetooth output. Start at low volume. The comparison tests the generated signal. Other players use their own audio paths.
5. To check OPPO’s onboard EQ, turn Phone EQ off, then choose **Buds → Enco Master EQ → Use** beside a saved slot. **Active** requires agreement between the earbud’s selected-ID and preset-list reports. If the music stays unchanged, tap **Use on phone** beside the saved slot. This maps the six bands to the current phone curve with Undo. You can do this without saving anything to the earbud.
6. **Also use Phone EQ** starts on in the confirmation dialog. This copies the curve after a confirmed save. Turn it off if you already hear the hardware EQ. The app remembers your choice. Phone EQ stays on independently after switching earbud presets. Disable it when comparing the built-in presets on their own.

## Other earbuds, headphones and speakers

1. Open **Buds** and choose a paired device to see [its phone settings](preview/DeviceProfile.png). Two devices with the same name have different address endings in the picker.
2. Tap **Flat**, **Voices**, **Deep bass** or **Cinema** to switch on Phone EQ. Open **Adjust balance** for left and right levels, or **Custom EQ** to design a curve and choose **Use phone EQ**. For more presets or the ten bands, open **Sound → Tuning**. Balance requires the regular EQ engine.
3. Set **Media volume ceiling** and **Pause on disconnect** for this device. You can edit these settings while offline or on a call. They apply when the selected device is available for music and the app has a connection.
4. To hear the result, select the same output in Android. Android 13 or newer checks for one matching Bluetooth media route, including LE Audio speakers. Older versions use a conservative A2DP check. Stop audio sharing if the route is ambiguous. Live Listen requires a recognized headset. The app keeps microphone playback off speakers and unidentified outputs.

**Buds** shows media keys and volume when Android confirms the selected output. Battery checks run when you open this tab and every two minutes while visible. Tap **Refresh battery** or **Check battery** to retry. The app uses identified earbud and case readings, the standard Bluetooth Battery Service or a level reported by Android. Some devices report only on changes. Android Settings may have a reading even when the app shows **Battery unavailable**.

**Find → Play find sound** works with other brands of earbuds, headphones and Bluetooth speakers. Remove headphones and earbuds first, check your media volume and confirm the device name. A pair of chirps repeats for six seconds. Tap **Stop sound** to end it early. Keep the app open and use one active Bluetooth media output. Calls, muted media, ambiguous routes and disconnected devices can prevent playback. This cannot ring offline buds or a closed case.

**Switch audio device** restores that pair’s A/B curves, draft, balance, EQ options, volume preferences, app assignments, automatic pause, break interval and preferred sleep duration. Your first selected device keeps the existing mix when you upgrade. Saved profiles in the library stay available across devices. **Setup → Connection → Forget in Enco Pod** clears the selected device’s profile and history. **Find** can keep an optional last known phone location and look for a matching signal.

**Earbud settings on Android** · The first check runs automatically. Use **Read earbud settings** to retry. Each [supported model](protocol/COMPATIBILITY.md#android-hardware-controls) shows the controls that answered. Change one setting, wait for confirmation and tap **Refresh earbud settings** after using the hardware buttons. Phone EQ remains available if a model does not respond.

**Skullcandy beta** · On Sesh ANC, try Noise control, Game mode and Music, Podcast or Movie under Earbud EQ. Sesh ANC Active and Push ANC Active can offer Bass boost in place of Movie. The preset selector needs a recognized preset table. It leaves saved curves intact. We verified reads on one Sesh ANC and tested changes in simulation. On the original [Sesh ANC](https://www.skullcandy.com/blogs/product-help/sesh-anc), connect both buds and hold either for three seconds to cycle noise modes.

<img src="preview/SeshControls.png" width="320" alt="Android 16 simulation of Sesh ANC showing noise control, Game mode, Music as the current earbud EQ and separate phone EQ">

**ANC, transparency, onboard EQ, game mode, multipoint controls, hardware chimes and gesture remapping** require supported hardware and a known control protocol. Generic mode sends no OPPO commands. Use the earbud’s physical controls or Android Bluetooth settings for any modes it offers. See the [compatibility research](protocol/COMPATIBILITY.md).

On Windows, open [Devices](preview/WindowsDevices.png) to choose a paired audio device or a Windows playback endpoint. See [standard audio controls](preview/WindowsAudio.png) and [generic EQ drafts](preview/WindowsDraft.png). **Copy for APO** exports a curve for an existing Equalizer APO setup. The portable app does not install drivers or apply a system-wide EQ.

## Where things live

| Screen | Controls | Screenshots |
| --- | --- | --- |
| [Buds](preview/Phone.png) | Battery, noise control, EQ, touch gestures, game mode, dual connection and listening modes | [Saved earbud slots](preview/MasterEQ.png) · [Gestures](preview/Touch.png) · [Connection card](preview/ConnectionCard.png) |
| [Sound](preview/Sound.png) | Tuning for EQ and volume, Assist for microphone tools and fit guidance, Ambience for background sound, Timers for sleep, automatic pause and playback history | [Custom EQ](preview/CustomEQ.png) · [Fine tune](preview/FineTune.png) · [My curves](preview/MyCurves.png) · [Phone EQ](preview/PhoneEQ.png) · [Assist](preview/Assist.png) · [Ambience](preview/Ambience.png) · [Timers](preview/Timers.png) |
| [Find](preview/Find.png) | Last saved location, nearby signal and ring controls when supported | [Find my buds](preview/Find.png) |
| [Setup](preview/Setup.png) | Appearance, connection, battery reminders, quick access, app routines, background access and diagnostics | [Quick access](preview/QuickAccess.png) · [App routines](preview/AppRoutines.png) · [Diagnostics](preview/Diagnostics.png) |
| [Windows](preview/Windows.png) | Tray controls, shortcuts, profile library and sleep timer | [EQ comparison](preview/WindowsCompare.png) · [Saved slots](preview/WindowsSlots.png) · [Timer](preview/WindowsTimer.png) |

## Set up your sound

1. Open **Sound → Tuning → Custom EQ**. With the earbuds connected you can also open **Buds → Enco Master EQ → Custom EQ**.
2. Start with Balanced, Bass, Voices, Warm, Detail or Cinema. Change Bass, Voices and Treble in Easy. For a precise change, tap a point or choose Fine tune, then adjust by 1 dB. Dragging a point up or down works too. Undo reverses the last edit. Reset restores the starting curve for that slot or a flat new curve.
3. Enable Preview on phone while editing. **Use phone EQ** maps the curve to the phone's ten bands. In Tuning, compare A and B or open **My profiles** for up to 30 saved sounds. **Sound Match** lets you choose between three pairs of temporary settings. The regular Android effect checks the parameters of both channels. Compatibility mode checks the native band levels. A player or HyperOS can still bypass Android's shared audio effects.
4. **My curves** keeps up to 30 copies of the original six-band settings on this phone. Name a curve and tap **Save a copy**. Load one to edit, audition or send it later. This library is separate from the ten-band **My profiles**. Loading or removing a local copy leaves the buds alone.
5. For a change that travels with the earbuds, choose **Save to buds**. With all three slots occupied, tap **Choose slot**, select the destination and review the name and curves before saving. **Keep old curve on phone** offers a local backup of the previous sound. When the library is full the dialog warns you. Cancel leaves the earbuds unchanged. You can also tap a saved name in **Enco Master EQ** to edit that slot directly. If the save is unconfirmed, refresh the list before retrying.
6. Under **Saved on your earbuds**, **Use** selects an existing curve. A profile called “My EQ” can appear multiple times. Use the slot number and curve description to tell them apart. “Active” requires both reports from the device. Both phone and earbud EQ can affect the same playback. Turn the phone EQ off to hear the earbud preset alone.
7. On Windows, open **Custom equalizer**. Compare **Draft A** with **Draft B** on the graph. **Save on PC** stores a local curve without changing Windows playback. Use the slot selector at the top and choose **Use on buds** to switch, or **Update buds** to replace a preset.

## Extras to try first

| Where | What to try |
| --- | --- |
| Buds → Listening modes | Choose Focus, Transit or Gaming. Edit any of the three to change its name, noise control, EQ, Game mode and optional 1, 5, 15 or 30 minute return. Try the one-minute Transparency button for a quick chat. Timers run only while the control session stays connected. Manual changes take priority. |
| Sound → Tuning | Enable the phone EQ for independent left/right balance. Personalized volume learns one stable media level per session after a minute of playback. After three samples in a time period, it can soften the next connection. It never raises volume. Reset learned levels to clear the samples. The spatial audio check reads Android's route support. |
| Sound → Timers | Set a 5–180 minute media sleep timer, add ten minutes or cancel it. Disconnecting cancels the timer. You can also enable pause on disconnect, pause when one bud starts charging, break reminders and seven days of local listening totals. Charging must be reported while both buds can still be read. The phone cannot infer ear removal from a missing battery value. Pause requests depend on the player and the detected media route. Break reminders count active playback and need notifications. |
| Sound → Assist | Try Live Listen, Conversation dip, or Adaptive noise control, one at a time. Adaptive noise control learns six seconds of quiet surroundings from the phone mic. It requests ANC after four louder seconds and restores Off or Transparency after twelve quieter seconds. Wind, pockets and automatic mic gain can affect results. This switches modes and cannot continuously vary ANC strength. Ear tip fit stores separate left and right size notes for manual comparisons. |
| Sound → Ambience | Choose Balanced, Bright, Dark, Rain or Waves. Set an independent level, enable quieter playback when Android reports other media, and choose a fade-out timer. This stops the ambience only. |
| Setup → Quick access | Add Noise control, Game mode, Quick chat or Phone EQ to Control center. Quick chat requests one minute of Transparency, then attempts to restore the last mode. Tap again to return early. The notification can also switch noise control and Game mode. |
| Setup → App routines | Assign a built-in preset, your current phone EQ or a sound from My profiles or My curves to each music, video or game app. Custom assignments keep a snapshot, so reassign a sound to use later edits. With usage access allowed, it temporarily overrides the regular phone EQ while that app is in front. The phone restores your previous curve when you leave. A manual change takes priority. Clear the app list to stop usage checks. |
| Setup → Battery & reminders | Opt into low-battery alerts, a left-behind reminder, or local battery history. Estimates need at least half an hour and enough discharge data. Turning off history clears it. The reminder waits at least one minute after a disconnect. HyperOS can delay it, and closing the case or switching hosts can trigger it. |

## What works where

- **Buds** shows reported battery levels, ANC, Off, Transparency, Game mode, dual connection and touch assignments. Use one change at a time. A control updates from a firmware reply. The connected-device list is read-only.
- **Sound** includes the three on-bud EQ presets when available. The curve editor works offline. Hardware saves need a custom EQ list from the firmware. The separate phone 10-band equalizer uses Android audio effects. Tap **Reapply EQ** to retry after a change of player, output or other sound enhancement. Some phone builds reject the shared effect and some players bypass it. The media volume ceiling checks the volume step periodically. It does not measure decibels or guarantee a sound exposure limit.
- **Live Listen** uses the phone mic and sends audio to the selected media route. Begin at low volume. Bluetooth adds delay. **Conversation dip** uses a local speech heuristic. People nearby and music can trigger it. It can request Transparency and restore the prior mode only while the control link works. Neither mode records to disk. Stop from Sound or the microphone notification.
- **Spoken app names** require cross-app notification access. Only the optional Android store target includes this feature. The direct APK does not read other apps’ notifications or offer its permission switch. Existing preferences stay local. The store target has not been published.
- **Find** keeps the built-in **Ring both earbuds** chime on supported OPPO firmware. **Remove both buds before using it.** Keep them connected until silent. If the link drops, the stop request may fail. The signal search checks only for the exact paired address, which the buds might never advertise over LE. It cannot determine distance or direction. The optional saved place is the phone location sampled while the app was open and connected. Only one point is kept. Use Clear to erase it. Maps and Find Hub launch separate apps.
- **Auto game mode** requires usage access and an app selection. It requests low latency during a supported connection and tries to restore it when leaving the selected game. A manual change takes priority. Latency varies. There is no guarantee of 47 ms on the Poco.
- **Windows** provides the tray flyout, popup, sound profiles, keyboard shortcuts and an optional pause request on disconnect. See the [Windows build instructions](windows/README.md#rebuilding-from-the-project-source).

## Using both devices

Enable Dual connection if the option appears. Pair the second device in its Bluetooth settings. Pause playback on one before starting on the other. If only one device gets control replies, end the other controller session. The two apps do not exchange data. There is no proprietary Apple handoff, Find My network, head tracking, precision direction finding, case speaker, verified wear sensor or firmware updater. [OPPO's notes](https://www.oppo.com/in/accessories/enco-buds3-pro-plus/) restrict Alive Audio and camera shortcuts to certain phones. Use HeyMelody for official updates.

## Verification and source

The [protocol guide](protocol/README.md) separates model data, related-device evidence, synthetic tests and the first real-earbud checks. See [verification](VERIFICATION.md) for build and device coverage. During the 1.1 checks the Android 15 emulator controlled the physical earbuds through the PC’s Bluetooth connection using the separate lab build. The earbuds confirmed changes and restoration of ANC, EQ and Game mode. In 1.3 the physical earbuds confirmed the Cinema replacement in slot 8 and reactivation of Detail in slot 9. The six gains and selection were checked again on a separate connection. This confirms the stored settings. Acoustic output was not measured. The physical Poco’s Bluetooth stack, audio routing and HyperOS background behavior still need on-phone verification.

The Android project under android/ uses Kotlin, Compose, Gradle 8.11.1, JDK 17 and Android SDK 36. With JAVA_HOME and ANDROID_HOME configured, run gradlew.bat testDebugUnitTest lintDebug from that folder. For a PC-only pass, run `gradlew.bat testDebugUnitTest -PhostUi` for the unit tests and the self-contained Compose screens. Run `gradlew.bat connectedDebugAndroidTest` with an Android 15 test emulator for the full instrumented suite. Debug builds use a separate application ID. The Windows PowerShell script package.ps1 creates a signed release. Use the [Play build instructions](play/README.md) to include an Android App Bundle. It stores the private signing key and a Windows user-protected credential under %LOCALAPPDATA%\EncoBuild\signing, outside the project. Keep that folder private and preserve it for updates. Losing the original key prevents signing upgrades over this install. The Windows build uses the pinned Python dependencies in windows/requirements.txt.

Manrope is distributed under the SIL Open Font License. Its license is bundled in both apps.
