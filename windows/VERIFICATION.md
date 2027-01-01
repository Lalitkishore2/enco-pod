# Windows verification

## 0.1.6 beta with multiple connected devices

The offline Windows suite passed 89 tests. Cases include speakers without a microphone, overlapping device names, LE Audio, simultaneous pairs, call-only devices, disappearing outputs, the return of a stereo route, partial failures and rollback. The tests also check that a previously selected microphone is retained while available.

On a Windows 11 PC, the app enumerated four connected Bluetooth audio devices. The live monitor switched among their records and back to the supported OPPO pair. Its device-specific controls disappeared on other models. Qualifying outputs also worked through explicit endpoint selection.

Windows accepted a short, low-level signal on three 48 kHz stereo endpoints and one 16 kHz mono hands-free endpoint. All four endpoint meters registered the signal and all four buffers drained. This does not measure the acoustic sound or certify a codec. The call-only device temporarily lost both endpoints and later returned. A cached Bluetooth connection alone cannot prove that audio is available.

| Physical device | Playback only | Music with a separate mic | Calls | Meter |
| --- | --- | --- | --- | --- |
| OPPO Enco Buds3 Pro+ | Passed | Passed | Passed | Left and right |
| Sesh ANC | Passed | Passed | Passed | Left and right |
| boAt Rockerz 518 | Passed | Passed | Passed | Left and right |
| Bose Mini II SoundLink | No stereo endpoint | No stereo endpoint | Passed | Mono |

All ten available profile changes selected the expected Windows defaults. The original three playback and three capture defaults were verified after each restore. The Bose later disconnected, so Windows could select a fallback for calls. No live conversation or microphone recording was used. The OPPO pair confirmed all three noise modes, all three factory EQ presets and both game mode states, followed by restoration. Saved presets and touch mappings stayed intact. Preset readback does not measure the acoustic EQ response.

These are Windows results. They do not establish Android, iOS or other firmware compatibility.

## Earlier Windows 1.4 verification

Ran on Windows 11 x64, build 26300, with Python 3.12.10 in a project-local virtual environment.

- `python -m unittest -v` completed successfully with 69 tests. Bluetooth packets, declines, timeouts, chime start and stop bytes, device changes, shortcut registration and audio routing use recorded inputs, synthetic cases and mocks.
- `ruff check *.py`, `ruff format --check *.py`, Python bytecode compilation and `python -m pip check` succeeded. No static type checker was configured.
- In 1.3 the cached Win32 paired-device list matched a disconnected OPPO Enco Buds3 Pro+. The Windows battery estimate was readable. Core Audio returned active playback and capture ports, and the Windows media-session manager opened. A hidden native Qt session created the tray icon and exited. These checks did not start playback or issue pause requests.
- `python package_windows.py` builds the onedir EXE, runs the bundled `--check` with offscreen Qt and verifies the ZIP's CRC. This exercises Qt SVG icons, supplied font and artwork, rendering, WinRT import, paired-device lookup and audio endpoint enumeration.
- Offscreen Qt checks covered 396 × 708 and 350 × 540 logical pixels with a 358-pixel-wide connection card. The compact controls scroll vertically. The noise mode button accepted Space without applying a simulated change before a report. Clicking the Audio tab switched panels. Escape hid the flyout. A declined touch update does not leave the unconfirmed value selected. Visual inspection covered the disconnected, waiting, connected, touch, audio, setup and custom EQ views. Run the tests with `$env:ENCO_TEST_IMAGES='1'` to regenerate the offscreen fixtures in `build/screens`. These contain constructed readings.
- Desktop 1.4 uses Manrope on layered charcoal glass with white selections and dark active text. Edge highlights and translucent surfaces use static Qt drawing. The main window and connection card share a cached grayscale rendering of the earbuds with the source alpha channel. Icons are cached and unchanged hardware reports skip redundant painting. The graph is backed by labeled native sliders. Color ratios are 13.61 to 1 for main labels on the brightest card shade, 8.32 to 1 for secondary labels, 16.61 to 1 on a white selection, 6.49 to 1 for muted text on the brightest hero shade and 7.02 to 1 for disabled text. The visual regression test checks that the visible EQ editor has neutral colors, a dark canvas and white selected controls. It also checks that a 396 × 708 window can display the EQ and chime actions without clipping.
- The 476-pixel-wide EQ editor and a 352 × 510 compact editor were exercised with PySide6 offscreen rendering. The compact case allowed vertical scrolling with zero horizontal overflow. Tests selected starter curves, dragged a point, used arrow keys, changed grouped gains, reset the curve and undid edits. The Cinema profile displays +2, -1 and +2 dB in Easy mode, matching Android. Tests check the 300 Hz and 4 kHz boundaries, positive and negative half-step rounding, relative gain changes and both slider limits. The PC library used an isolated temporary settings file for saving, recalling, removing and restoring drafts. Additional states covered invalid multibyte names, unreported slots, full memory, a simultaneous external edit, a disconnect, duplicate submission, an unconfirmed change and a subsequent successful retry. A synthetic packet test confirmed that a write acknowledgement, an early list push or a response to another request cannot by itself confirm a custom save.
- Local PC saves persist profile data only. Hardware application may affect the selected sound on the linked phone. Qt tests used isolated settings and mock devices. The separate hardware check below used the same serialization and report code.
- The slot picker distinguishes duplicate “My EQ” entries by ID and recognizes matching curves. Tests cover the actual three-slot report, readback after an unchanged selection, a stale edit, an acknowledgement for the wrong ID and a nonmatching list. The two Windows draft buffers have independent edits and undo histories. The exhaustive six-band check covered 30,927 combinations of an original gain group and a requested Easy level. It confirmed the displayed level, valid gains and untouched outside bands on every change.
- Sleep timer tests cover starting, adding time, cancellation, loss of the selected output, disconnection and a late wake. The app requests pause only with the matching selected endpoint and a playing media session.

## Device and EQ checks in 1.4

- Regression tests initially reproduced two independent failures. A selected flag in the preset list could overwrite a different active EQ ID. A list response could also end a save before a new active-ID reply. The new tests verify matching names, gains, frequencies, active IDs, selected flags and request numbers. They reject stale or malformed replies, changes to the slot while waiting and a conflicting active EQ. The historical device capture still identifies Cinema in slot 8 and Detail active in slot 9.
- Bluetooth enumeration tests use synthetic Win32 records. Class and service masks follow [Microsoft’s Bluetooth definitions](https://github.com/microsoft/win32metadata/blob/main/generation/WinSDK/RecompiledIdlHeaders/shared/bthdef.h). They cover automatic choice, multiple pairs, authenticated devices, a missing saved selection, duplicate names and an explicit Windows endpoint even when it has the same title as the OPPO model. A generic selection starts no vendor session. Rejected targets never reach socket creation. The OPPO command path requires a verified product ID.
- The offscreen UI switched from an Enco session to synthetic TWS i12 earbuds while a timer was active. It dropped old controls, ignored late reports, canceled the timer and avoided a pause request. Windows volume and microphone tests use fake endpoints and stop volume changes if the default output changes to a similarly named pair. The Music selector now initializes a valid mic when one is available.
- The generic EQ view keeps local drafts and exports the band values and headroom as Equalizer APO text. Clipboard calls were mocked. No Windows audio filter was installed or modified. Tests did not play audio, and they cannot establish a change in the physical earbuds’ frequency response.

## Physical custom EQ in 1.3

The Windows Bluetooth connection identified product 06A010, firmware 110.110.100. The authorized edit returned ID 8 for Cinema and ID 9 for Detail. A new control connection read the complete matching list and active ID 9. Slot 7 was untouched. Those 1.3 measurements verify persistence and the selection reported by the device. The test did not record sound or measure frequency response. See the [protocol record](../VERIFICATION.md).

## Earlier 1.1 checks with the earbuds connected

The Windows session independently read firmware 110.110.100, both levels at 50%, case 1%, ANC on, Original Sound, Game mode off, ten gesture records and two connected devices. It closed the control socket cleanly. Settings changes for the three authorized checks came from the Android lab session through the separate relay. See the [Android verification record](../VERIFICATION.md). This follow-up added regression tests and a developer relay. The 1.3 package includes the updated editor and palette.

## Remaining checks

Confirm the device-specific modes and gestures with the procedure in the project's protocol notes. Also verify a full Windows disconnect and reconnect, tray behavior on the target monitor, live key registration, playback app compatibility and restoration of the user's selected microphone. Windows decides whether it uses stereo or hands-free. A separate audio application can hold the headset microphone. Screen-reader behavior, high-contrast mode and laptop sleep/resume were not tested.
