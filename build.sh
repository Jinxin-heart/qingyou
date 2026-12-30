#!/usr/bin/env bash
# Manual Android build (no Gradle): aapt2 + javac + d8 + zipalign + apksigner.
# Requires: JDK 17, Android SDK platform 34 + build-tools 34 under ../.tools/android-sdk
# (override with ANDROID_HOME).
set -euo pipefail
export LC_ALL=C.UTF-8 LANG=C.UTF-8
cd "$(dirname "$0")"
# Prefer persistent local JDK if system javac is absent
if ! command -v javac >/dev/null 2>&1 && [ -x "$HOME/workspace/.tools/jdk/bin/javac" ]; then
  export PATH="$HOME/workspace/.tools/jdk/bin:$PATH"
fi

ANDROID_HOME="${ANDROID_HOME:-$HOME/workspace/.tools/android-sdk}"
BT="$ANDROID_HOME/build-tools/34.0.0"
ANDROID_JAR="$ANDROID_HOME/platforms/android-34/android.jar"
OUT_DIR="${OUT_DIR:-$HOME/workspace/your_files/qingyouji}"
FLAVOR="${FLAVOR:-normal}"
if [ "$FLAVOR" = "dev" ]; then
  PKG="com.jin.qingyouji.dev"
  APP_LABEL="青悠记·开发"
  APK="$OUT_DIR/青悠记-开发者版.apk"
  DEV_FLAG=true
else
  PKG="com.jin.qingyouji"
  APP_LABEL="青悠记"
  APK="$OUT_DIR/青悠记.apk"
  DEV_FLAG=false
fi
BUILD="build-$FLAVOR"
KEYSTORE=qingyouji.keystore
KS_PASS="${KS_PASS:-$(cat .ks-pass 2>/dev/null || true)}"
if [ -z "$KS_PASS" ]; then echo "Set KS_PASS env or create .ks-pass (never commit it)"; exit 1; fi

rm -rf "$BUILD"
mkdir -p "$BUILD/compiled" "$BUILD/gen/com/jin/qingyouji" "$BUILD/classes" "$BUILD/dex" "$OUT_DIR"
# flavor manifest: package + label differ, code package stays com.jin.qingyouji
sed -e "s/package=\"com.jin.qingyouji\"/package=\"$PKG\"/" \
    -e "s/android:label=\"青悠记\"/android:label=\"$APP_LABEL\"/g" \
    AndroidManifest.xml > "$BUILD/AndroidManifest.xml"
cat > "$BUILD/gen/com/jin/qingyouji/BuildConfig.java" <<EOF
package com.jin.qingyouji;
public final class BuildConfig {
    public static final boolean DEV = $DEV_FLAG;
    public static final String VERSION = "2.1";
}
EOF

echo "== aapt2 compile =="
"$BT/aapt2" compile --dir res -o "$BUILD/compiled/res.zip"

echo "== aapt2 link =="
"$BT/aapt2" link \
  -o "$BUILD/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$BUILD/AndroidManifest.xml" \
  --custom-package com.jin.qingyouji \
  --java "$BUILD/gen" \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code 12 \
  --version-name 2.1 \
  "$BUILD/compiled/res.zip"

echo "== javac =="
find src "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -cp "$ANDROID_JAR" \
  -d "$BUILD/classes" @"$BUILD/sources.txt"

echo "== d8 =="
find "$BUILD/classes" -name '*.class' > "$BUILD/classes.txt"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$BUILD/dex" @"$BUILD/classes.txt"

echo "== package =="
cp "$BUILD/unsigned.apk" "$BUILD/with-dex.apk"
(cd "$BUILD/dex" && zip -q ../with-dex.apk classes.dex)
"$BT/zipalign" -f 4 "$BUILD/with-dex.apk" "$BUILD/aligned.apk"

if [ ! -f "$KEYSTORE" ]; then
  echo "== generating local signing keystore =="
  keytool -genkeypair -keystore "$KEYSTORE" -alias qingyouji \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -dname "CN=Qingyouji, OU=Personal, O=jin, L=Local, ST=Local, C=CN"
fi

echo "== apksigner =="
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-key-alias qingyouji \
  --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --v4-signing-enabled false --out "$APK" "$BUILD/aligned.apk"
"$BT/apksigner" verify --verbose "$APK"

echo "APK: $APK"
ls -lh "$APK"
sha256sum "$APK"
"$BT/aapt2" dump badging "$APK" | head -20
