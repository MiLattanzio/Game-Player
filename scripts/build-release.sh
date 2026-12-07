#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source version.properties

release_tag="${1:-v$VERSION_NAME}"
if [[ "$release_tag" != "v$VERSION_NAME" ]]; then
    printf 'Il tag %s non corrisponde alla versione v%s.\n' "$release_tag" "$VERSION_NAME" >&2
    exit 1
fi
for setting in ANDROID_KEYSTORE_PATH ANDROID_KEYSTORE_PASSWORD ANDROID_KEY_ALIAS ANDROID_KEY_PASSWORD; do
    if [[ -z "${!setting:-}" ]]; then
        printf 'Variabile di firma mancante: %s\n' "$setting" >&2
        exit 1
    fi
done

sdk_dir="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
tools_dir="$sdk_dir/build-tools/36.0.0"
./gradlew --no-daemon :app:assembleRelease :app:lintRelease
apk="app/build/outputs/apk/release/app-release.apk"
"$tools_dir/apksigner" verify --verbose --print-certs "$apk"
badging="$("$tools_dir/aapt2" dump badging "$apk")"
if [[ "$badging" == *"application-debuggable"* ]]; then
    printf 'La build di distribuzione non deve essere debuggabile.\n' >&2
    exit 1
fi
if [[ "$badging" != *"versionCode='$VERSION_CODE' versionName='$VERSION_NAME'"* ]]; then
    printf 'La versione nell’APK non corrisponde a version.properties.\n' >&2
    exit 1
fi
mkdir -p build/release
output="GamePlayer-$release_tag.apk"
cp "$apk" "build/release/$output"
(cd build/release && sha256sum "$output" > "$output.sha256")
printf 'APK firmato: build/release/%s\n' "$output"
