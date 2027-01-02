# Enco Pod for Google Play

The signed [Android build 21](https://github.com/Lalitkishore2/enco-pod/releases/tag/v0.1.6-beta.21) is distributed free through GitHub. It targets Android 16 and runs from Android 9. Its application ID is `dev.encopod`. [Use the web player](https://lalitkishore2.github.io/enco-pod/player/) to play local files without installing an APK.

Google Play publication is on hold. The following notes document the optional Play bundle for version 0.1.6-beta. No Play Console registration is needed to download the APK from GitHub.

## Build and verify

The packager builds the signed direct APK with `assembleRelease` and the separate offline Play bundle with `bundlePlay`. Only the direct APK has a web updater, network permissions, persisted update jobs and install permissions. Keep the experimental `store` variant out of Play submissions.

Use JDK 17, Android SDK platform 36, Build Tools 35.0.0 and 36.0.0, Python 3 and [bundletool](https://developer.android.com/tools/bundletool). The Windows script keeps the signing key outside the checkout. Confirm the original key is present before packaging an update. A new signing identity cannot update existing installs.

From the repository root in PowerShell, with `ANDROID_HOME` and `JAVA_HOME` configured, run

```powershell
$out = Join-Path $PWD "release/Play-0.1.6-beta-21"
.\android\package.ps1 -Destination $out -IncludeBundle
python play/check_bundle.py $out $env:BUNDLETOOL_JAR
```

Set `BUNDLETOOL_JAR` to the local bundletool all-in-one JAR. The check verifies signatures, manifest flags, native library and ZIP alignment, and ten device configurations. Compare the printed signer with [the published fingerprint](../SECURITY.md). The temporary split APKs are signed locally for testing only.

Upload only **Enco-Pod.aab** from this folder when authorized. The APK has the same signer and version code but includes the web updater. The experimental Gradle build type named `store` includes a notification listener and is outside this review. Never distribute signing material with either file.

## Console checklist

- [ ] Register and verify an account. [Google charges US$25 once](https://support.google.com/googleplay/android-developer/answer/6112435?hl=en). Confirm identity, device verification and public developer details with the owner. Account setup remains pending.
- [ ] [Create the app](https://support.google.com/googleplay/android-developer/answer/9859152?hl=en), using English (US), App, Free and Music & Audio. Confirm package availability, distribution countries and the owner's required **public support email**. [GitHub Issues](https://github.com/Lalitkishore2/enco-pod/issues) handles public questions in the meantime. Avoid posting private information.
- [ ] Use the [listing copy](listing/) and review the icon, feature graphic and four phone screenshots in the local submission kit. Website [Enco Pod](https://lalitkishore2.github.io/enco-pod/). Privacy policy [Enco Pod for Android](https://lalitkishore2.github.io/enco-pod/privacy/).
- [ ] Review [app content and permissions](policy.md), record real demonstrations, complete the declarations and review the final delivered permission list. Check Google's [current target API](https://support.google.com/googleplay/android-developer/answer/11926878) before upload.
- [ ] Decide [Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756) with the owner before enrollment. To retain in-place updates from the GitHub build, preserve the original **app signing** certificate using Google's supported key import process. Reusing only the upload key does not ensure this. Keep backups private. Compare the Play-delivered signer and verify a real upgrade.
- [ ] Use internal testing, inspect pre-launch reports and run the [device checklist](testing.md) with consent. Resolve any policy or compatibility findings. A replacement upload may need a higher version code.
- [ ] For a new personal account, run [closed testing](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en) with at least 12 testers continuously opted in for at least 14 days before applying for production access. Keep feedback and document changes. Production access and app review are separate decisions.

Installing through Play avoids downloading a standalone APK in Chrome. No distribution channel guarantees that Play Protect will stay silent. Keep it on, accept a scan if requested, and stop installation if it reports a threat.
