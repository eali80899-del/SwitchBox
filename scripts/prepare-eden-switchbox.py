#!/usr/bin/env python3
"""Apply the pinned SwitchBox launcher patch to the Eden Android source checkout."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

repo = Path(__file__).resolve().parents[1]
eden = repo / "eden"
app = eden / "src/android/app"
manifest = app / "src/main/AndroidManifest.xml"
gradle = app / "build.gradle.kts"
activity_src = repo / "integration/eden-patches/SwitchBoxHomeActivity.kt"
activity_dst = app / "src/main/java/org/yuzu/yuzu_emu/ui/main/SwitchBoxHomeActivity.kt"

for required in (manifest, gradle, activity_src):
    if not required.is_file():
        raise SystemExit(f"Missing required integration input: {required}")

activity_dst.parent.mkdir(parents=True, exist_ok=True)
activity_dst.write_text(activity_src.read_text(encoding="utf-8"), encoding="utf-8")

text = gradle.read_text(encoding="utf-8")
old_app_id = 'applicationId = "dev.eden.eden_emulator"'
if old_app_id not in text:
    raise SystemExit("Pinned Eden Gradle file changed: applicationId anchor not found")
text = text.replace(old_app_id, 'applicationId = "com.switchbox.app"', 1)
old_label = 'manifestPlaceholders += mapOf("appNameBase" to "Eden")'
if old_label not in text:
    raise SystemExit("Pinned Eden Gradle file changed: mainline app-name anchor not found")
text = text.replace(
    old_label,
    'manifestPlaceholders += mapOf("appNameBase" to "SwitchBox")',
    1
)
gradle.write_text(text, encoding="utf-8")

ET.register_namespace("android", "http://schemas.android.com/apk/res/android")
ET.register_namespace("tools", "http://schemas.android.com/tools")
tree = ET.parse(manifest)
root = tree.getroot()
android = "{http://schemas.android.com/apk/res/android}"
app_node = root.find("application")
if app_node is None:
    raise SystemExit("Eden manifest has no application node")

main_activity = None
for node in app_node.findall("activity"):
    if node.get(android + "name") == "org.yuzu.yuzu_emu.ui.main.MainActivity":
        main_activity = node
        break
if main_activity is None:
    raise SystemExit("Pinned Eden launcher activity anchor not found")

# Keep Eden's original activity available internally, but move the launcher icon
# to SwitchBox's file-selection screen.
for intent_filter in list(main_activity.findall("intent-filter")):
    actions = {
        action.get(android + "name")
        for action in intent_filter.findall("action")
    }
    if "android.intent.action.MAIN" in actions:
        main_activity.remove(intent_filter)

if not any(
    node.get(android + "name") == "org.yuzu.yuzu_emu.ui.main.SwitchBoxHomeActivity"
    for node in app_node.findall("activity")
):
    home = ET.Element("activity", {
        android + "name": "org.yuzu.yuzu_emu.ui.main.SwitchBoxHomeActivity",
        android + "exported": "true",
        android + "theme": "@style/Theme.Yuzu.Splash.Main",
    })
    intent_filter = ET.SubElement(home, "intent-filter")
    ET.SubElement(intent_filter, "action", {android + "name": "android.intent.action.MAIN"})
    ET.SubElement(intent_filter, "category", {android + "name": "android.intent.category.LAUNCHER"})
    app_node.insert(0, home)

tree.write(manifest, encoding="utf-8", xml_declaration=True)
print("Applied SwitchBox launcher patch to pinned Eden Android source.")
