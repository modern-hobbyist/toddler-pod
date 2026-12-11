#!/usr/bin/env bash
# Builds build/toddlerpod.apk with the bare SDK tools (no Gradle).
set -euo pipefail
cd "$(dirname "$0")"

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
SDK="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
BT="$SDK/build-tools/34.0.0"
JAR="$SDK/platforms/android-34/android.jar"
OUT=build

rm -rf "$OUT" && mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes" "$OUT/dex"

"$BT/aapt2" compile --dir app/res -o "$OUT/res/res.zip"
"$BT/aapt2" link -I "$JAR" --manifest app/AndroidManifest.xml \
  --min-sdk-version 17 --target-sdk-version 29 --debug-mode \
  --java "$OUT/gen" -o "$OUT/unsigned.apk" "$OUT/res/res.zip"

"$JAVA_HOME/bin/javac" -source 8 -target 8 -Xlint:-options -encoding UTF-8 \
  -bootclasspath "$JAR" -d "$OUT/classes" \
  $(find app/src "$OUT/gen" -name '*.java')

"$BT/d8" --min-api 17 --lib "$JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
(cd "$OUT/dex" && zip -q -u ../unsigned.apk classes.dex)

"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

KS=debug.keystore
if [ ! -f "$KS" ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KS" -storepass android -keypass android \
    -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Toddler Pod Debug" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT/toddlerpod.apk" "$OUT/aligned.apk"

echo "built $OUT/toddlerpod.apk"
