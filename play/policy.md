# Android app content review

These draft answers cover the offline build 18 **play** bundle. Check them against the final upload and Console questionnaire. The public [Android policy](https://lalitkishore2.github.io/enco-pod/privacy/) and the offline Setup screen use [one source](../android/app/src/main/res/raw/privacy.txt). The direct APK's opt-out update checker is excluded from the Play bundle. The public support email is pending.

## Access and data

No login, payments, ads or advertising ID. No account creation. For app access, explain the hardware dependency in the review notes. The editor, local drafts, QR tools and policy can be explored offline. Pair a Bluetooth media output in system settings to test audio effects with a compatible player. Hardware controls require a [compatible model](../protocol/COMPATIBILITY.md) and successful device responses.

The draft [Data safety](https://support.google.com/googleplay/android-developer/answer/10787469) answer is **no developer collection or sharing** for this build. It has no Internet permission, analytics or remote service. On-device processing and explicit user-directed exports are distinct. Reassess transfers, libraries and permissions for every package change. The website and other apps have their own processing.

| Access | User action and scope | What remains |
| --- | --- | --- |
| Nearby devices, Bluetooth and audio settings | Select a paired device, apply EQ or use supported device controls | Selected device identifiers, preferences and optional local history. Device settings can persist on the earbuds. |
| Microphone | Start a mode in Sound → Assist. An explanation precedes permission. Processing can continue in the background until stopped. | No saved recording. Stop in Assist or from the ongoing notification. |
| Approximate or precise location | Opt in to Last known place while the app is open. A short nearby signal search separately requires precise location. | One replaceable point per pair, with a clear action. No background location permission. Opening Maps sends the point to a chosen app. |
| Usage access and app visibility | Select apps for routines. Active rules check the foreground app locally while connected. | Rule choices stay local. Revoke in Android settings. No broad package inventory permission. |
| Notifications and overlay | Opt into status, alerts or an optional connection card. Preview needs no overlay grant. | Information can be visible on screen. Revoke special access in Android settings. |
| QR, profile sharing and diagnostics | Choose an image or use a camera app. Explicitly copy or share a profile or diagnostic. | No broad photo access. The recipient or clipboard controls exported copies. |

Clear app data or uninstall to remove local app records. Do not include identifiers, locations or private recordings in GitHub reports. Review [User Data requirements](https://support.google.com/googleplay/android-developer/answer/10144311) including disclosure placement and permission-denial paths.

## Foreground service declaration drafts

Attach actual [demonstration videos](https://support.google.com/googleplay/android-developer/answer/13392821) accessible to reviewers. Each should start in the app and show initiation, the notification, background behavior and termination. Use a paired test device, hide private notifications and avoid capturing bystanders. These demonstrations still require hardware.

| Type | Purpose and impact of interruption | Demonstrate |
| --- | --- | --- |
| connectedDevice | Maintains a user-selected Bluetooth session for status and control. Interruption loses the live session. | Start from a paired output, show battery or connection status after leaving the app, then end the current session in Setup → Connection. Show optional automatic reconnect separately. |
| microphone | Provides live listening, local speech detection or adaptive noise response during a user-started session. Deferral would prevent real-time response. | Show the Assist disclosure, grant the microphone, start a mode at low volume, leave the app and stop from the notification. Confirm the mic indicator clears. |
| mediaPlayback | Plays user-selected ambient audio while the screen is locked. Deferral interrupts playback. | Start a background sound under Sound → Ambience, return home, show playback and tap Stop. |

## Owner review before submission

Complete the content rating, target age, ads, app access, data safety and [health declaration](https://support.google.com/googleplay/android-developer/answer/14738291) in Console. Review listening summaries, fit tools, volume reminders and Live Listen against current hearing or wellness categories. Avoid diagnostic, hearing-aid, clinical or guaranteed protection claims. Confirm intended audience, countries, applicable content rights, developer contact details and any special-access explanations requested by Google. No ratings, declarations or terms have been submitted.
