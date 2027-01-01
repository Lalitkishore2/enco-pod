# Enco Pod 1.6

The sharing action sits next to ten-band controls. It works while earbuds are disconnected. Each importer requires a local preview and explicit confirmation. It applies only to the selected A/B draft. Saved profiles and onboard EQ have separate actions. The direct Android build keeps the microphone and fit tools in Assist. Only the store target can request permission for spoken notification names.

Android chooses navigation according to usable window dimensions and text scale, including split screen. A wide window gets four side destinations and can condense to accessible icons. The bottom navigation remains in portrait and very short windows. Guidance for a manufacturer-specific background settings activity appears only on compatible devices.

The native iOS project uses Listen, Sound and Devices. A single-column portrait screen becomes two columns when the window and text size permit. The selected output is separate from the optional Bluetooth battery accessory. The native player and web app independently apply their curves to local tracks. The browser uses a transport and an editor side by side on wide displays. All three mobile experiences share ten presets, two comparison slots and easy or ten-band adjustments.

The device picker separates a paired identity from a playback route. Other brands get Android playback controls, an optional device-level battery read and a direct route to phone sound settings. Manufacturer-only rows only appear on the corresponding control profile. The editor keeps temporary listening, local copies, phone processing and hardware writes distinct. Playback options contain session routing and the alternate Android equalizer. Windows separates generic audio endpoints from the OPPO protocol and offers copying a draft for Equalizer APO.

Graphite is the default on both platforms. Android also offers Silver and System. The connected view puts battery readings, noise control and the current EQ above the fold. Select a starting sound, move a slider or graph point, then choose where to save. A visible selection, a numeric gain and a labelled control describe the same change.

## Navigation

The four bottom destinations are Buds, Sound, Find and Setup. Sound keeps Tuning, Assist, Ambience and Timers in sight. Each remembers its own scroll position. Small screens and large text can use two rows. Settings are grouped by purpose, with their own heading and Back control. Tapping a selected main destination returns to the top. An editor launched from Enco Master EQ returns to the preset list.

Tuning separates the sound saved on the earbuds from the phone's software effects. A tap on a saved name edits it. A separate Use button reselects the unchanged preset. For entries called “My EQ”, an exact match against a starter curve supplies a label and the device ID remains visible. The same distinction appears in the Windows picker. A dashed graph overlays a second Windows draft for comparison.

## State plan

| State | Behavior |
| --- | --- |
| New, offline, no permission | Offer EQ immediately. Keep pairing separate. Explain how to enable device saving. |
| Connecting or partial | Keep editing available. Require a real preset list for writes. |
| First preset | Offer a named six-band draft and six starting curves. |
| Existing or full list | Respect reported band limits and IDs. Offer Choose slot as the next action when all three are occupied. Compare the old and new curves in a second confirmation step. |
| Long, duplicate or blank names | Show a nearby explanation. Prevent invalid saves. Cancelling a name edit discards that edit. Unchanged duplicate firmware names stay valid. |
| Busy, rejected or disconnected during save | Prevent repeat submissions, preserve draft and make retries explicit. |
| Saved | Distinguish phone processing from on-device storage and current selection. |
| Large type | Wrap labels, allow scrolling and provide text alternatives to graph interactions. |

My curves keeps exact frequency and gain records without carrying a hardware destination. My profiles contains the separate ten-band phone mixes. Users can make a local backup from the replacement dialog. Existing local copies are never replaced automatically. App routines take a snapshot of the chosen mix and restore the usual phone effect when the app leaves the foreground.

## Verification and privacy

Phone EQ reads both channels, the enabled status, all ten frequencies and gains and the channel trims before showing success. Temporary previews end on navigation, backgrounding or loss of the Enco route. Earbud writes use the separate device readback. Failure leaves the draft available for another attempt. App routines watch for foreground changes only when rules are configured. Listening history stores daily playback totals, is off by default and clears when disabled.

## Rendering

On Android, the glass effect comes from a fixed radial light, translucent charcoal surfaces and a thin directional edge. The drawing cache holds gradients, the EQ curve and its fill between changes. The editor keeps gains in memory during a drag, reuses six projected starter curves and persists a draft when the gesture ends. The release build enables R8 optimization and resource shrinking. The interface uses no backdrop capture, real-time blur or idle shimmer. Selection changes and the ten-band EQ graph update immediately. The normal dashboard ignores frame counts and unchanged replies. Diagnostics and the control session continue to see every frame. A small drawing node handles press, focus and hover feedback on the primary navigation and selectable controls, with no per-frame animation job.

The Windows tray uses locally painted panels and cached artwork. The two apps share starter curves. The Windows library stores settings, while Android can also apply local audio effects.

## Type and contrast

The Manrope family uses a 4 dp spacing scale and 16 dp gutters. Sliders have a narrow rail and a minimum 48 dp touch area. Text and control samples use these approximate sRGB contrast ratios against conservative background swatches.

| Android theme | Reference background | Body | Secondary |
| --- | --- | --- | --- |
| Graphite | #424244 | #FAFAFA at 9.61 to 1 | #C5C5CA at 5.83 to 1 |
| Silver | #DEDEE1 | #131315 at 13.82 to 1 | #515155 at 5.88 to 1 |

These are palette calculations. Translucent pixels and disabled controls vary. Error and low-charge states retain a warning tint alongside text.
