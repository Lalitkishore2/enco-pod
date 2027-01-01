"""Structural checks on hosts without Xcode. Install pbxproj, tree-sitter, tree-sitter-swift."""
import json
import plistlib
import re
import struct
from pathlib import Path
from xml.etree import ElementTree

import tree_sitter_swift
from pbxproj import XcodeProject
from tree_sitter import Language, Parser

root = Path(__file__).resolve().parent
app = root / "EncoPod"
project = root / "EncoPod.xcodeproj"
p = XcodeProject.load(str(project / "project.pbxproj"))
scheme = ElementTree.parse(project / "xcshareddata/xcschemes/EncoPod.xcscheme")
targets = {target.name: target for target in p.objects.get_targets()}
assert set(targets) == {"EncoPod", "EncoPodTests"}
for item in scheme.findall(".//BuildableReference"):
    assert item.get("BlueprintIdentifier") == targets[item.get("BlueprintName")].get_id()
parser = Parser(Language(tree_sitter_swift.language()))
for name, target in targets.items():
    files = list((root / name).glob("*.swift"))
    for path in files:
        tree = parser.parse(path.read_bytes())
        assert not tree.root_node.has_error, f"Swift grammar check failed in {path}"
    sections = {}
    for key in target.buildPhases:
        phase = p.objects[key]
        sections[phase.isa] = {p.objects[p.objects[key].fileRef].path for key in phase.files}
    assert sections["PBXSourcesBuildPhase"] == {path.name for path in files}
    if name == "EncoPod":
        assert sections["PBXResourcesBuildPhase"] == {"Assets.xcassets", "PrivacyInfo.xcprivacy"}
    print(f"{name}: {len(files)} Swift sources, syntax and target membership OK")
info = plistlib.loads((app / "Info.plist").read_bytes())
assert info["NSBluetoothAlwaysUsageDescription"] and "NSMicrophoneUsageDescription" not in info
assert info["NSCameraUsageDescription"] and "NSPhotoLibraryUsageDescription" not in info
assert info["UIBackgroundModes"] == ["audio"] and len(info["UISupportedInterfaceOrientations~ipad"]) == 4
privacy = plistlib.loads((app / "PrivacyInfo.xcprivacy").read_bytes())
assert not privacy["NSPrivacyTracking"] and not privacy["NSPrivacyCollectedDataTypes"]
for item in (app / "Assets.xcassets").rglob("Contents.json"):
    for image in json.loads(item.read_text()).get("images", []):
        if "filename" not in image:
            continue
        data = (item.parent / image["filename"]).read_bytes()
        assert data.startswith(b"\x89PNG\r\n\x1a\n")
        if image.get("size") == "1024x1024":
            assert struct.unpack(">IIBB", data[16:26]) == (1024, 1024, 8, 2)
print("Scheme, application and privacy property lists and images OK")
android = root.parent / "android/app/src/main/java/dev/encopod/ListeningPolicy.kt"
web = root.parent / "web/index.html"
if android.exists() and web.exists():
    gradle = (root.parent / "android/app/build.gradle").read_text(encoding="utf-8")
    version = re.search(r"versionName '([^']+)'", gradle).group(1)
    build = re.search(r"versionCode (\d+)", gradle).group(1)
    configs = p.objects[targets["EncoPod"].buildConfigurationList].buildConfigurations
    for key in configs:
        settings = p.objects[key].buildSettings
        assert settings.MARKETING_VERSION == version.removesuffix("-beta") and str(settings.CURRENT_PROJECT_VERSION) == build
    def arrays(pattern, path):
        return {name: [int(n) for n in nums.split(",")]
                for name, nums in re.findall(pattern, path.read_text(encoding="utf-8"))}
    mobile = arrays(r'SoundCurve\("([^"]+)", \[([0-9, -]+)\]\)', app / "SoundLibrary.swift")
    android_curves = arrays(r'"([^"]+)" to listOf\(([0-9, -]+)\)', android)
    android_curves["Flat"] = [0] * 10
    browser = arrays(r"\n  '?([A-Za-z ]+)'?:\s*\[([0-9, -]+)\]", web)
    assert mobile == android_curves == browser and len(mobile) == 10
    print("All ten named curves match Android and web values.")
print("This does not compile Swift or execute XCTest. Use the shared Xcode scheme on macOS.")
