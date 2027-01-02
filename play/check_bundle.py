"""Check the release artifacts using JDK 17, Android Build Tools 36 and bundletool."""
import argparse
import json
import os
from pathlib import Path
import re
import struct
import subprocess
import tempfile
import xml.etree.ElementTree as ET
import zipfile


def run(*args):
    result = subprocess.run(args, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if result.returncode:
        raise RuntimeError(result.stdout + result.stderr)
    return result.stdout


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def check_elf(bundle):
    with zipfile.ZipFile(bundle) as z:
        for name in z.namelist():
            if not name.endswith(".so"):
                continue
            data = z.read(name)
            require(data[:4] == b"\x7fELF" and data[5] == 1, name)
            wide = data[4] == 2
            offset = struct.unpack_from("<Q" if wide else "<I", data, 32 if wide else 28)[0]
            step, count = struct.unpack_from("<HH", data, 54 if wide else 42)
            # Inspect every PT_LOAD segment, not just ZIP storage alignment.
            aligns = [struct.unpack_from("<Q" if wide else "<I", data, pos + (48 if wide else 28))[0]
                      for pos in range(offset, offset + step * count, step)
                      if struct.unpack_from("<I", data, pos)[0] == 1]
            require(aligns and (not wide or min(aligns) >= 16384), name)
            print(name, "minimum LOAD alignment", min(aligns))


def check_manifest(xml):
    root = ET.fromstring(xml)
    ns = "{http://schemas.android.com/apk/res/android}"
    require(root.get("package") == "dev.encopod", "Wrong package")
    sdk = root.find("uses-sdk")
    require(sdk.get(ns+"minSdkVersion") == "28" and int(sdk.get(ns+"targetSdkVersion")) >= 36, "SDK range")
    app = root.find("application")
    require(app.get(ns+"debuggable") != "true" and app.get(ns+"allowBackup") == "false", "Application flags")
    require(all(f.get(ns+"required") == "false" for f in root.findall("uses-feature")), "Required hardware")
    forbidden = {"INTERNET", "BIND_NOTIFICATION_LISTENER_SERVICE", "BIND_ACCESSIBILITY_SERVICE",
                 "QUERY_ALL_PACKAGES", "ACCESS_BACKGROUND_LOCATION", "REQUEST_INSTALL_PACKAGES",
                 "UPDATE_PACKAGES_WITHOUT_USER_ACTION", "RECEIVE_BOOT_COMPLETED", "ACCESS_NETWORK_STATE",
                 "READ_SMS", "RECEIVE_SMS", "READ_MEDIA_AUDIO", "READ_MEDIA_IMAGES"}
    uses = {value.split(".")[-1] for elem in root.iter() for value in elem.attrib.values()
            if value.startswith("android.permission.")}
    require(not (uses & forbidden), f"Review permissions {uses & forbidden}")
    print(root.get("package"), root.get(ns+"versionName"), "build", root.get(ns+"versionCode"))


def check_delivery(java, bundle, align, work):
    archive = work / "test.apks"
    # Locally generated splits are test-only. The uploaded file is the original signed AAB.
    run(*java, "build-apks", f"--bundle={bundle}", f"--output={archive}", "--max-threads=2")
    for sdk, abi, dpi, locale in [
        (28, "armeabi-v7a", 240, "en-IN"), (29, "x86", 320, "de-DE"), (30, "arm64-v8a", 480, "hi-IN"),
        (31, "arm64-v8a", 420, "es-ES"), (32, "x86_64", 280, "fr-FR"), (33, "arm64-v8a", 560, "ko-KR"),
        (34, "arm64-v8a", 400, "zh-CN"), (35, "x86_64", 420, "en-US"), (36, "arm64-v8a", 440, "ja-JP"),
        (36, "x86_64", 420, "en-US")
    ]:
        spec = work / "device.json"
        spec.write_text(json.dumps(dict(sdkVersion=sdk, supportedAbis=[abi],
                                        screenDensity=dpi, supportedLocales=[locale])), encoding="utf-8")
        out = work / f"{sdk}-{abi}"
        run(*java, "extract-apks", f"--apks={archive}", f"--device-spec={spec}", f"--output-dir={out}")
        splits = list(out.glob("*.apk"))
        require(any(abi.replace("-", "_") in p.name for p in splits) and
                any("master" in p.name for p in splits), f"Missing splits for {sdk} {abi}")
        for split in splits:
            run(*align, split)
        print(sdk, abi, dpi, locale, len(splits), "aligned splits")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path, help="Folder containing Enco-Pod.aab and Enco-Pod.apk")
    parser.add_argument("bundletool", type=Path, help="Path to the bundletool all-in-one JAR")
    args = parser.parse_args()
    files = args.folder.resolve()
    bundle, apk = files / "Enco-Pod.aab", files / "Enco-Pod.apk"
    tools = Path(os.environ["ANDROID_HOME"]) / "build-tools" / "36.0.0"
    align = (tools / ("zipalign.exe" if os.name == "nt" else "zipalign"), "-c", "-P", "16", "4")
    java = ("java", "-Xmx440m", "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1", "-jar", args.bundletool)
    run(*java, "validate", f"--bundle={bundle}")
    require("jar verified." in run("jarsigner", "-J-Duser.language=en", "-verify", bundle), "Unsigned AAB")
    cert = run("keytool", "-J-Duser.language=en", "-printcert", "-jarfile", bundle).replace(":", "").lower()
    signed = run("java", "-jar", tools / "lib/apksigner.jar", "verify", "--print-certs", apk)
    digest = re.search(r"certificate SHA-256 digest: ([a-f0-9]{64})", signed)
    require(digest and digest[1] in cert, "Different APK and bundle signers")
    print("Matching signer", digest[1])
    check_manifest(run(*java, "dump", "manifest", f"--bundle={bundle}", "--module=base"))
    require("PAGE_ALIGNMENT_16K" in run(*java, "dump", "config", f"--bundle={bundle}"), "Bundle alignment")
    check_elf(bundle)
    run(*align, apk)
    with tempfile.TemporaryDirectory() as folder:
        check_delivery(java, bundle, align, Path(folder))
