#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
sdk_dir="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
tools_dir="$sdk_dir/build-tools/36.0.0"
platform_jar="$sdk_dir/platforms/android-36/android.jar"
out="build/device-checks"
mkdir -p "$out/classes" "$out/dex"
"$tools_dir/aapt2" link -o "$out/base.apk" -I "$platform_jar" --manifest tests/AndroidManifest.xml -A fixtures/web-game
javac -source 11 -target 11 -encoding UTF-8 -classpath "$platform_jar:build/local/classes.jar" -d "$out/classes" tests/DeviceChecks.java tests/FixtureDocumentsProvider.java
jar cf "$out/classes.jar" -C "$out/classes" .
"$tools_dir/d8" --lib "$platform_jar" --classpath build/local/classes.jar --min-api 31 --output "$out/dex" "$out/classes.jar"
python3 - <<'PY'
import zipfile
with zipfile.ZipFile('build/device-checks/base.apk','a') as apk:
    apk.write('build/device-checks/dex/classes.dex','classes.dex')
PY
"$tools_dir/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
"$tools_dir/apksigner" sign --ks build/local/debug.keystore --ks-pass pass:android --out "$out/checks.apk" "$out/aligned.apk"
