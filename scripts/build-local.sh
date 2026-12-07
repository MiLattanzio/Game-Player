#!/usr/bin/env bash
set -euo pipefail
project_dir="$(cd "$(dirname "$0")/.." && pwd)"
source "$project_dir/version.properties"
sdk_dir="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
tools_dir="$sdk_dir/build-tools/36.0.0"
platform_jar="$sdk_dir/platforms/android-36/android.jar"
output_dir="$project_dir/build/local"
mkdir -p "$output_dir/classes" "$output_dir/generated" "$output_dir/dex" "$output_dir/res"
rm -rf "$output_dir/classes" "$output_dir/generated" "$output_dir/dex"
mkdir -p "$output_dir/classes" "$output_dir/generated" "$output_dir/dex"
"$tools_dir/aapt2" compile --dir "$project_dir/app/src/main/res" -o "$output_dir/resources.zip"
python3 - "$project_dir" "$output_dir" <<'PY'
import sys, xml.etree.ElementTree as ET
from pathlib import Path
ET.register_namespace('android', 'http://schemas.android.com/apk/res/android')
tree = ET.parse(Path(sys.argv[1]) / 'app/src/main/AndroidManifest.xml')
tree.getroot().set('package', 'it.gameplayer')
tree.getroot().find('application').set('{http://schemas.android.com/apk/res/android}debuggable', 'true')
tree.write(Path(sys.argv[2]) / 'AndroidManifest.xml', encoding='utf-8', xml_declaration=True)
PY
"$tools_dir/aapt2" link -o "$output_dir/resources.apk" -I "$platform_jar" --manifest "$output_dir/AndroidManifest.xml" --java "$output_dir/generated" -A "$project_dir/app/src/main/assets" --min-sdk-version 31 --target-sdk-version 36 --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" "$output_dir/resources.zip"
find "$project_dir/app/src/main/java" "$output_dir/generated" -name '*.java' -print > "$output_dir/sources.txt"
javac -source 11 -target 11 -encoding UTF-8 -classpath "$platform_jar" -d "$output_dir/classes" @"$output_dir/sources.txt"
jar cf "$output_dir/classes.jar" -C "$output_dir/classes" .
"$tools_dir/d8" --lib "$platform_jar" --min-api 31 --output "$output_dir/dex" "$output_dir/classes.jar"
cp "$output_dir/resources.apk" "$output_dir/unsigned.apk"
python3 - "$output_dir" <<'PY'
import sys, zipfile
from pathlib import Path
root = Path(sys.argv[1])
with zipfile.ZipFile(root / 'unsigned.apk', 'a', zipfile.ZIP_DEFLATED) as apk:
    for dex in sorted((root / 'dex').glob('*.dex')):
        apk.write(dex, dex.name)
PY
"$tools_dir/zipalign" -f 4 "$output_dir/unsigned.apk" "$output_dir/aligned.apk"
if [ ! -f "$output_dir/debug.keystore" ]; then
    keytool -genkeypair -keystore "$output_dir/debug.keystore" -storepass android -keypass android -alias androiddebugkey -dname 'CN=Android Debug,O=Android,C=US' -keyalg RSA -keysize 2048 -validity 10000
fi
"$tools_dir/apksigner" sign --ks "$output_dir/debug.keystore" --ks-pass pass:android --key-pass pass:android --out "$output_dir/GamePlayer-debug.apk" "$output_dir/aligned.apk"
"$tools_dir/apksigner" verify "$output_dir/GamePlayer-debug.apk"
printf 'APK: %s\n' "$output_dir/GamePlayer-debug.apk"
