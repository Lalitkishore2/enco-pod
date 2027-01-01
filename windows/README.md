# Enco Pod 0.1.6 beta for Windows

Start with the [source build](#rebuilding-from-the-project-source) on Windows x64. Open **EncoPod.exe** in the generated dist/EncoPod folder. Keep the entire folder together, including _internal. This project distributes Windows source only.

The default Windows theme uses charcoal glass panels with white selections. Enco Pod draws the highlights locally and respects the Windows preference for reduced animation. It does not capture the desktop for blur.

## Getting started

1. Click **Devices** at the top and select **Pair in Bluetooth settings**. Connect the headphones in Windows. Open **Devices** again and select your pair. The selection is remembered on this PC. Use **Automatic** to clear it.
2. Left, right and case appear when the buds report levels. A lightning symbol indicates a reported charge. A dash means no reading. A single **cached** Windows estimate can be old. It never fills an individual meter.
3. With OPPO Enco Buds3 Pro+, keep the stock Bluetooth name. Wait for the model and capabilities to load. If the link is busy, close other earbud apps and reconnect. Pick a noise mode or Enco Master EQ. Game mode, dual connection, hold-to-cycle, individual tap actions, firmware and connected host names appear as available. You can build custom EQ profiles offline. Saving to the earbuds requires a valid preset-list reply. Earbud settings can carry over to your phone. A saved EQ and an audible result are separate checks. Wait for confirmation before changing another setting. Turning off dual connection may disconnect the second host.
4. If a chime is available, **remove both earbuds first** before ringing them. This rings both together. Keep the control window open. Enco Pod sends a stop after five seconds or when you select Stop. If the link drops, the stop may fail. Put the buds in their case and wait until silent before wearing.
5. The X button and Escape hide the flyout. Click its tray icon to reopen it. Right-click for shortcuts or Quit. The taskbar overflow menu may hide the icon. To remove Enco Pod, turn off Start with Windows first, quit, then remove the extracted folder.

## Choosing a device

| Devices menu | What it controls |
| --- | --- |
| Automatic | Prefers a single connected pair of Enco Buds3 Pro+. Otherwise chooses one connected audio record. If several other pairs are connected, pick one explicitly. |
| Paired Bluetooth audio | Shows authenticated Bluetooth Classic devices with the Audio/Video class, the Audio service bit or the exact Enco name. Windows can report a cached battery level. Connection alerts, pause, sleep timer, volume and microphone profiles use Windows support. |
| Windows outputs · Audio only | Select an available playback endpoint by ID. Try this for LE Audio, a renamed pair, an unusual brand or an audio device missing from the Bluetooth list. This follows the Windows output and cannot read a Bluetooth battery. Choose the microphone manually. |

If a device shows only a hands-free output, Calls can still work while Music is unavailable. Connect its stereo output in Windows. The Audio page refreshes while open, even if the Bluetooth device stays connected throughout.

For a speaker or headphones without a mic, choose **Keep current microphones** and then **Music · Playback only**. This changes the three Windows playback defaults and leaves microphone defaults alone. You can also choose a microphone for Music. Check the selected input before switching profiles.

When Windows labels overlap, for example “TWS” and “TWS Stereo”, choose the exact endpoint under **Windows outputs**. Name matching stays off for those two records while both are connected. This keeps changes from reaching the wrong output.

The list uses [Windows Bluetooth device enumeration](https://learn.microsoft.com/en-us/windows/win32/api/bluetoothapis/nf-bluetoothapis-bluetoothfindfirstdevice), which omits LE-only records. The Windows output list uses active Core Audio endpoints. Selecting a device here never changes Windows defaults on its own. When a saved device disappears, the app waits for it. Switching pairs cancels the media timer and clears old readings.

If two connected pairs share a name, the paired list adds the last four address digits. Choose a specific playback output for audio controls. For unmatched Windows device names, the same playback-output option avoids guessing which device to adjust.

A generic pair uses Windows audio controls even without a vendor app. Only the supported OPPO profile can use onboard EQ, touch, chime, dual connection, noise control or game mode. Other models may support those features via their own buttons or companion software.

## Custom equalizer

Open **Custom equalizer** or **EQ drafts** under My buds or from the tray menu. Choose Balanced, Bass, Voices, Warm, Detail or Cinema. These are Enco Pod starting curves. Use **Easy** to move the bass (up to 300 Hz), voices (above 300 Hz and below 4 kHz) or treble (4 kHz and above) together. Sliders show the rounded average for each group. Taking a slider to either end sets every band in that group to the limit. **Fine tune** exposes each frequency. Drag a point directly or focus the graph, use left and right to choose a point and up and down to change its gain by 1 dB. Reset returns to flat. Undo recovers up to 32 edits during this session.

**Save on PC** keeps a named curve in this Windows account. Open **PC library** to reuse it, remove it or undo the last removal. Local saves have no audio effect by themselves. **Save to buds** sends the curve to a new slot when the connected pair reports available space. To edit an existing slot, select it before choosing a sound profile or loading a local draft. **Update buds** replaces that earbud profile and may activate it on both hosts. A name must fit 20 UTF-8 bytes. You can keep editing a draft if the link drops. The app checks the name, frequency bands, gains, slot ID and selected flag. A second request must return the same active EQ ID. If activation is unconfirmed, refresh before retrying.

The slot picker at the top shows the actual device ID and marks the active curve. A factory name such as “My EQ” may appear more than once. When the gains match a known shape, the picker adds a description like Detail or Flat -6 dB. This leaves the stored name intact. **Use on buds** resends the unchanged slot and checks for its selected flag. **Draft A** and **Draft B** retain independent edits. A dashed line shows the other curve. Neither drafts nor A/B comparison filters Windows audio. If two settings sound identical despite matching readbacks, use a built-in preset to check the connection and compare with other effects off. The app cannot measure your earbuds’ acoustic response.

**Copy for APO** places a preamp and frequency/gain pairs on the clipboard. It is also in **PC library → Copy for Equalizer APO**. If you already use [Equalizer APO](https://sourceforge.net/p/equalizerapo/wiki/Configuration%20reference/), paste the two lines into the configuration for the intended output. The preamp reserves headroom equal to the largest boost. This optional export never installs an audio driver, changes system EQ or submits an earbud command. Applying both onboard and PC EQ can stack their effects.

## Windows audio and shortcuts

Use **Audio → Media sleep timer** with the chosen device selected as the Windows default output. You can extend or cancel the timer. When time runs out, Enco Pod checks the current media session and its output before requesting pause. If you disconnect or the device wakes more than a minute late, the pause is skipped.

Use **Audio** to change the playback device and choose an alternate microphone for music or a recognized headset mic for calls. If automatic matching is unavailable, choose a Windows output and select the desired microphone in the Music profile. These actions change Windows defaults for console, multimedia and communication roles. Restore previous defaults works during this app session if the old devices remain available. Windows 11 typically exposes one playback endpoint. Selecting a separate mic helps Windows keep stereo playback. A conferencing app that opens the earbud mic can still trigger hands-free mode. Close that app or change its own input setting. This app never disables drivers or Bluetooth services.

The connection card is on by default. Start at sign-in, auto-pause and global shortcuts are opt-in under Setup. Pause asks the current Windows media session to pause when the selected device disconnects after being the default output. This depends on Windows media-session support. It cannot detect an earbud being removed.

| Keys | Action |
| --- | --- |
| Ctrl + Alt + E | Show or hide the flyout |
| Ctrl + Alt + N | Cycle ANC, Off and Transparency on supported Enco hardware |
| Ctrl + Alt + G | Toggle game mode on supported Enco hardware |

Shortcuts can conflict with other apps. Disabling Global shortcuts unregisters them. Enco Pod keeps settings under the current user and only adds a Windows Run entry if sign-in is enabled. It does not record audio or send telemetry.

## Verification boundary

Firmware 110.110.100 reported custom slots 7, 8 and 9. The authorized Windows Bluetooth test replaced slot 8 with Cinema and reselected the existing Detail curve in slot 9. A new connection confirmed the saved curves. The test exercised the wire protocol. The desktop editor itself was checked against recorded and simulated reports. Protocol tests include both real reply samples and constructed inputs. Auto-pause, key registration, audio routing and connection notifications still need manual checks. No firmware updates are implemented. The OPPO transport rechecks the authenticated address, connection and exact paired name before opening its control socket. Hardware changes require product ID 06A010 and a matching capability and reading. If the firmware omits its product ID, Windows audio controls remain available.

## Rebuilding from the project source

Inside the windows source directory with Python 3.12 x64 available, run the following in PowerShell. Regenerating the bundle replaces the generated dist/EncoPod folder. Do not store your files in it.

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\ruff.exe check *.py
.\.venv\Scripts\python.exe -m unittest -v
.\.venv\Scripts\python.exe package_windows.py
```

Use the bundled --check flag to create and close an offscreen window for packaging checks. It reads OS device information without opening a Bluetooth socket, changing settings or registering shortcuts.

## Credits

Enco Pod uses the Manrope font under OFL and the unmodified, dynamically loaded Qt, PySide6 and Shiboken 6.12.1 libraries under LGPL v3. The accompanying licenses directory includes license texts. You may replace these libraries with compatible versions, modify them and debug those changes. See [Qt source packages](https://download.qt.io/archive/qt/) and [Qt for Python sources](https://code.qt.io/cgit/pyside/pyside-setup.git/). Additional dependencies include CPython, comtypes, Pycaw, psutil, PyWinRT and the PyInstaller bootloader. See the source project's protocol notes for [QuickBuds profile data](https://github.com/spizganed/QuickBuds/blob/4c593a31a89005b0e9c334776f374cc2390a06bc/app/src/main/assets/models.json), [protocol evidence](https://github.com/spizganed/QuickBuds/blob/4c593a31a89005b0e9c334776f374cc2390a06bc/docs/OPPO-PROTOCOL.md), [Windows Bluetooth profiles](https://learn.microsoft.com/en-us/windows-hardware/design/accessory-guidelines/bluetooth-accessory-guidelines/bluetooth-accessory-guidelines-classic-audio) and verification limits.
