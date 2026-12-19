#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
tools="$sdk/build-tools/${BUILD_TOOLS:-34.0.0}"
jar="$sdk/platforms/android-34/android.jar"
test -x "$tools/aapt2" && test -f "$jar" || { echo "Set ANDROID_HOME and install platform 34 and build-tools 34.0.0" >&2; exit 1; }
mkdir -p build
tmp=$(mktemp -d "$PWD/build/tmp.XXXXXX")
trap 'rm -rf "$tmp"' EXIT
key="$PWD/build/local-debug.jks"
if [ ! -f "$key" ]; then
 keytool -genkeypair -keystore "$key" -alias local -keyalg RSA -keysize 2048 -validity 3650 -storepass android -keypass android -dname "CN=Local Android Debug"
fi
"$tools/aapt2" link -I "$jar" --manifest AndroidManifest.xml -o "$tmp/base.apk"
javac --release 8 -Xlint:all,-options -g:none -cp "$jar" -d "$tmp" src/*.java
"$tools/d8" --min-api 29 --lib "$jar" --output "$tmp" "$tmp"/nl/robot/d435shot/*.class
zip -qj "$tmp/base.apk" "$tmp/classes.dex"
"$tools/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --out build/bench.apk "$tmp/aligned.apk"
"$tools/apksigner" verify build/bench.apk
echo 'Verified build/bench.apk'
