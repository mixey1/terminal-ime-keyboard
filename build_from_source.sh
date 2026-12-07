#!/usr/bin/env bash
set -euo pipefail

BASE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BUILD_DIR="$BASE/apk-build/source-build"
ANDROID_JAR="$BASE/apk-build/android.jar"
KEYSTORE="$HOME/.android/debug.keystore"
OUTPUT_APK="$BUILD_DIR/TerminalIME_from_source.apk"

for tool in javac d8 aapt apksigner keytool python3; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        printf 'Missing required tool: %s\n' "$tool" >&2
        exit 1
    fi
done

for path in "$ANDROID_JAR" "$BASE/AndroidManifest.xml" "$BASE/src/org/terminalime" "$BASE/res"; do
    if [ ! -e "$path" ]; then
        printf 'Required project input is missing: %s\n' "$path" >&2
        exit 1
    fi
done

mkdir -p "$BUILD_DIR"
WORK_DIR="$(mktemp -d "$BUILD_DIR/tmp.XXXXXX")"
trap 'rm -rf "$WORK_DIR"' EXIT

CLASSES_DIR="$WORK_DIR/classes"
DEX_DIR="$WORK_DIR/dex"
RES_DIR="$WORK_DIR/res"
MANIFEST="$WORK_DIR/AndroidManifest.xml"
BASE_APK="$WORK_DIR/base.apk"
UNSIGNED_APK="$WORK_DIR/unsigned.apk"
SIGNED_APK="$WORK_DIR/signed.apk"
mkdir -p "$CLASSES_DIR" "$DEX_DIR" "$RES_DIR"
cp -R "$BASE/res/." "$RES_DIR/"

python3 - "$RES_DIR/values/strings.xml" "$RES_DIR/values/styles.xml" <<'PY'
import sys
import xml.etree.ElementTree as ET

strings_path, styles_path = sys.argv[1:]
strings_tree = ET.parse(strings_path)
styles_tree = ET.parse(styles_path)
strings_root = strings_tree.getroot()
styles_root = styles_tree.getroot()

for item in list(strings_root):
    if item.tag == "color" and item.get("name") == "white":
        strings_root.remove(item)

if not any(
    item.tag == "string" and item.get("name") == "ime_name"
    for item in strings_root
):
    ET.SubElement(strings_root, "string", {"name": "ime_name"}).text = "TerminalIME"

themes = [
    item for item in styles_root
    if item.tag == "style" and item.get("name") == "AppTheme"
]
if len(themes) > 1:
    raise SystemExit("Duplicate AppTheme definitions in styles resources")
theme = themes[0] if themes else ET.SubElement(
    styles_root, "style", {"name": "AppTheme"}
)
theme.set("parent", "android:Theme")
theme.clear()
theme.set("name", "AppTheme")
theme.set("parent", "android:Theme")

strings_tree.write(strings_path, encoding="utf-8", xml_declaration=True)
styles_tree.write(styles_path, encoding="utf-8", xml_declaration=True)
PY

python3 - "$BASE/AndroidManifest.xml" "$MANIFEST" <<'PY'
import sys
import xml.etree.ElementTree as ET

android_ns = "http://schemas.android.com/apk/res/android"
ET.register_namespace("android", android_ns)
source_path, output_path = sys.argv[1:]
tree = ET.parse(source_path)
root = tree.getroot()
root.set(f"{{{android_ns}}}versionCode", "6")
root.set(f"{{{android_ns}}}versionName", "1.5")

sdk = next((child for child in root if child.tag == "uses-sdk"), None)
if sdk is None:
    sdk = ET.Element("uses-sdk")
    root.insert(0, sdk)
sdk.set(f"{{{android_ns}}}minSdkVersion", "21")
sdk.set(f"{{{android_ns}}}targetSdkVersion", "34")

permission_name = "android.permission.VIBRATE"
if not any(
    child.tag == "uses-permission"
    and child.get(f"{{{android_ns}}}name") == permission_name
    for child in root
):
    permission = ET.Element(
        "uses-permission",
        {f"{{{android_ns}}}name": permission_name},
    )
    root.insert(list(root).index(sdk) + 1, permission)

application = next((child for child in root if child.tag == "application"), None)
activity = None
if application is not None:
    activity = next(
        (
            candidate
            for candidate in application
            if candidate.tag == "activity"
            and candidate.get(f"{{{android_ns}}}name") in (
                ".SettingsActivity",
                "org.terminalime.SettingsActivity",
            )
        ),
        None,
    )
if activity is None:
    raise SystemExit("SettingsActivity is missing from AndroidManifest.xml")

has_launcher = any(
    child.tag == "intent-filter"
    and any(
        entry.tag == "action"
        and entry.get(f"{{{android_ns}}}name") == "android.intent.action.MAIN"
        for entry in child
    )
    and any(
        entry.tag == "category"
        and entry.get(f"{{{android_ns}}}name") == "android.intent.category.LAUNCHER"
        for entry in child
    )
    for child in activity
)
if not has_launcher:
    intent_filter = ET.SubElement(activity, "intent-filter")
    ET.SubElement(
        intent_filter,
        "action",
        {f"{{{android_ns}}}name": "android.intent.action.MAIN"},
    )
    ET.SubElement(
        intent_filter,
        "category",
        {f"{{{android_ns}}}name": "android.intent.category.LAUNCHER"},
    )

tree.write(output_path, encoding="utf-8", xml_declaration=True)
PY

echo "[1/5] Compiling Java sources..."
javac --release 17 -encoding UTF-8 \
    -classpath "$ANDROID_JAR" \
    -d "$CLASSES_DIR" \
    "$BASE"/src/org/terminalime/*.java

echo "[2/5] Converting classes to DEX..."
mapfile -d '' CLASS_FILES < <(find "$CLASSES_DIR" -type f -name '*.class' -print0)
if [ "${#CLASS_FILES[@]}" -eq 0 ]; then
    echo "No compiled Java classes were produced." >&2
    exit 1
fi
d8 --lib "$ANDROID_JAR" --output "$DEX_DIR" "${CLASS_FILES[@]}"
if [ ! -s "$DEX_DIR/classes.dex" ]; then
    echo "d8 did not produce classes.dex." >&2
    exit 1
fi

echo "[3/5] Packaging manifest and resources with aapt..."
aapt package -f \
    -M "$MANIFEST" \
    -S "$RES_DIR" \
    -A "$BASE/assets" \
    -I "$ANDROID_JAR" \
    -F "$BASE_APK"

echo "[4/5] Adding DEX and signing..."
python3 - "$BASE_APK" "$DEX_DIR/classes.dex" "$UNSIGNED_APK" <<'PY'
import sys
import zipfile

base_apk, dex_path, output_apk = sys.argv[1:]
with zipfile.ZipFile(base_apk, "r") as source, \
        zipfile.ZipFile(output_apk, "w") as output:
    names = set()
    for info in source.infolist():
        name = info.filename
        if name == "classes.dex" or name.startswith("META-INF/"):
            continue
        if name in names:
            raise SystemExit(f"Duplicate APK entry: {name}")
        names.add(name)
        output.writestr(info, source.read(name))
    if "AndroidManifest.xml" not in names:
        raise SystemExit("aapt output is missing AndroidManifest.xml")
    output.write(dex_path, "classes.dex", compress_type=zipfile.ZIP_DEFLATED)
PY

if [ ! -f "$KEYSTORE" ]; then
    echo "Creating a local debug keystore..."
    mkdir -p "$(dirname "$KEYSTORE")"
    keytool -genkeypair -noprompt \
        -keystore "$KEYSTORE" \
        -storepass android -keypass android \
        -alias androiddebugkey \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US"
fi

apksigner sign \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --ks "$KEYSTORE" \
    --ks-pass pass:android \
    --ks-key-alias androiddebugkey \
    --key-pass pass:android \
    --out "$SIGNED_APK" \
    "$UNSIGNED_APK"
apksigner verify --verbose "$SIGNED_APK"

echo "[5/5] Saving APK..."
mv -f "$SIGNED_APK" "$OUTPUT_APK"
printf 'Build complete: %s\n' "$OUTPUT_APK"

DOWNLOAD_DIR="/storage/emulated/0/Download"
if [ -d "$DOWNLOAD_DIR" ] && [ -w "$DOWNLOAD_DIR" ]; then
    cp "$OUTPUT_APK" "$DOWNLOAD_DIR/TerminalIME_from_source.apk"
    printf 'Copied to: %s/TerminalIME_from_source.apk\n' "$DOWNLOAD_DIR"
else
    echo "Download folder is not writable; copy the APK there manually if needed."
fi
