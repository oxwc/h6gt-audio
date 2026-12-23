#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT_DIR"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
BT="${BUILD_TOOLS_DIR:-$SDK/build-tools/36.0.0}"
PLAT="${PLATFORM_DIR:-$SDK/platforms/android-34}"
OUT="${OUT_DIR:-build/out}"

KEYSTORE="${KEYSTORE:-$HOME/.android/debug.keystore}"
KS_PASS="${KS_PASS:-pass:android}"
KEY_PASS="${KEY_PASS:-pass:android}"

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

"$BT/aapt2" compile --dir res -o "$OUT/resources.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" \
  -I "$PLAT/android.jar" \
  --manifest AndroidManifest.xml \
  --java "$OUT/gen" \
  "$OUT/resources.zip"

javac --release 8 -cp "$PLAT/android.jar:$PLAT/optional/android.car.jar" \
  -d "$OUT/classes" \
  $(find src "$OUT/gen" -name "*.java")

jar cf "$OUT/classes.jar" -C "$OUT/classes" .

"$BT/d8" --min-api 28 --lib "$PLAT/android.jar" --output "$OUT/dex" $(find "$OUT/classes" -name "*.class")
cp "$OUT/unsigned.apk" "$OUT/aligned.apk"
ALIGNED_ABS="$(cd "$OUT" && pwd)/aligned.apk"
(cd "$OUT/dex" && zip -q -u "$ALIGNED_ABS" classes.dex)
"$BT/zipalign" -f 4 "$OUT/aligned.apk" "$OUT/aligned_tmp.apk"
mv "$OUT/aligned_tmp.apk" "$OUT/aligned.apk"

"$BT/apksigner" sign --ks "$KEYSTORE" \
  --ks-pass "$KS_PASS" --key-pass "$KEY_PASS" \
  --out "$OUT/dts-persist.apk" "$OUT/aligned.apk"

"$BT/apksigner" verify --print-certs "$OUT/dts-persist.apk"
echo "Built: $OUT/dts-persist.apk"
