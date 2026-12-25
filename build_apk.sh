#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ROOT="$REPO_ROOT/android"
BUILD="$REPO_ROOT/build"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"
BT="$SDK/build-tools/${BUILD_TOOLS_VERSION:-35.0.0}"
PLATFORM="$SDK/platforms/${ANDROID_PLATFORM:-android-35}/android.jar"

KEYSTORE="${KEYSTORE_PATH:-$REPO_ROOT/debug.jks}"
KEY_ALIAS="${KEY_ALIAS:-deepstudy-debug}"
KEYSTORE_PASS="${KEYSTORE_PASS:-android}"
KEY_PASS="${KEY_PASS:-$KEYSTORE_PASS}"

VERSION_CODE="${VERSION_CODE:-14}"
VERSION_NAME="${VERSION_NAME:-1.5.6}"
OUT_APK="${OUT_APK:-$REPO_ROOT/DeepStudy.apk}"

if [ ! -f "$PLATFORM" ]; then
  echo "ERROR: Android platform JAR not found at $PLATFORM" >&2
  echo "Set ANDROID_HOME (and optionally BUILD_TOOLS_VERSION / ANDROID_PLATFORM)." >&2
  exit 1
fi

rm -rf "$BUILD"
mkdir -p "$BUILD/compiled" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"

# Generate a local debug keystore if none was supplied
if [ ! -f "$KEYSTORE" ]; then
  echo "==> Generating local debug keystore at $KEYSTORE..."
  keytool -genkeypair -noprompt \
    -keystore "$KEYSTORE" \
    -alias "$KEY_ALIAS" \
    -keyalg RSA -keysize 2048 \
    -validity 9125 \
    -storepass "$KEYSTORE_PASS" \
    -keypass "$KEY_PASS" \
    -dname "CN=DeepStudy Debug, O=DeepStudy, C=IN"
fi

echo "==> Bundling offline web asset..."
python3 "$REPO_ROOT/scripts/prepare_assets.py"

echo "==> Compiling resources with aapt2..."
"$BT/aapt2" compile --dir "$ROOT/res" -o "$BUILD/compiled/res.zip"

echo "==> Linking APK with aapt2..."
"$BT/aapt2" link \
  -I "$PLATFORM" \
  --manifest "$ROOT/AndroidManifest.xml" \
  --min-sdk-version 24 \
  --target-sdk-version 35 \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  -A "$ROOT/assets" \
  --java "$BUILD/gen" \
  -o "$BUILD/unsigned.apk" \
  "$BUILD/compiled/res.zip"

echo "==> Compiling Java sources..."
javac --release 11 \
  -classpath "$PLATFORM" \
  -d "$BUILD/classes" \
  "$BUILD/gen/com/deepstudy/app/R.java" \
  "$ROOT/src/com/deepstudy/app/FocusBlockerService.java" \
  "$ROOT/src/com/deepstudy/app/MainActivity.java"

echo "==> Running d8..."
"$BT/d8" \
  --lib "$PLATFORM" \
  --min-api 24 \
  --output "$BUILD/dex" \
  $(find "$BUILD/classes" -name '*.class')

echo "==> Adding classes.dex to APK..."
python3 - <<PY
import zipfile
with zipfile.ZipFile("$BUILD/unsigned.apk", "a", compression=zipfile.ZIP_DEFLATED) as z:
    z.write("$BUILD/dex/classes.dex", "classes.dex")
PY

echo "==> Aligning APK..."
"$BT/zipalign" -p -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

echo "==> Signing APK..."
"$BT/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$KEYSTORE_PASS" \
  --key-pass "pass:$KEY_PASS" \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$OUT_APK" \
  "$BUILD/aligned.apk"

echo "==> Verifying APK..."
"$BT/apksigner" verify --verbose "$OUT_APK"
"$BT/zipalign" -c -p 4 "$OUT_APK"
ls -lh "$OUT_APK"
