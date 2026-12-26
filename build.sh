#!/usr/bin/env bash
# Build reproduzível do NoUI v1 — Java puro, sem Gradle/AndroidX.
# Requer a toolchain em ./toolchain (Temurin JDK 17 + SDK platform 34 + build-tools 34).
set -euo pipefail

AQUI="$(cd "$(dirname "$0")" && pwd)"
export JAVA_HOME="$AQUI/toolchain/jdk"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="$AQUI/toolchain/sdk"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
APP="$AQUI/app"
BUILD="$AQUI/build"
SAIDA="$HOME/workspace/your_files/NoUI-v1.8.apk"
KEYSTORE="$AQUI/noui-debug.keystore"

rm -rf "$BUILD"
mkdir -p "$BUILD/res-compiled" "$BUILD/classes" "$BUILD/dex" "$(dirname "$SAIDA")"

echo "== aapt2 compile =="
"$BT/aapt2" compile --dir "$APP/res" -o "$BUILD/res-compiled"

echo "== aapt2 link =="
"$BT/aapt2" link \
    -o "$BUILD/noui-unsigned.apk" \
    -I "$ANDROID_JAR" \
    --manifest "$APP/AndroidManifest.xml" \
    --min-sdk-version 26 \
    --target-sdk-version 34 \
    --version-code 12 \
    --version-name 0.1.8 \
    "$BUILD"/res-compiled/*.flat

echo "== javac =="
find "$APP/src" -name '*.java' > "$BUILD/fontes.txt"
javac --release 11 -encoding UTF-8 \
    -classpath "$ANDROID_JAR" \
    -d "$BUILD/classes" @"$BUILD/fontes.txt"

echo "== d8 =="
"$BT/d8" --release --min-api 26 --lib "$ANDROID_JAR" \
    --output "$BUILD/dex" $(find "$BUILD/classes" -name '*.class')

echo "== empacotar dex =="
cd "$BUILD/dex"
zip -q "$BUILD/noui-unsigned.apk" classes.dex
cd "$AQUI"

echo "== zipalign =="
"$BT/zipalign" -f 4 "$BUILD/noui-unsigned.apk" "$BUILD/noui-aligned.apk"

if [ ! -f "$KEYSTORE" ]; then
    echo "== gerar chave debug =="
    keytool -genkeypair -keystore "$KEYSTORE" -alias noui \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -storepass noui-debug -keypass noui-debug \
        -dname "CN=NoUI Debug, O=Jacob, C=BR"
fi

echo "== assinar =="
"$BT/apksigner" sign \
    --ks "$KEYSTORE" --ks-key-alias noui \
    --ks-pass pass:noui-debug --key-pass pass:noui-debug \
    --out "$SAIDA" "$BUILD/noui-aligned.apk"

echo "== verificar =="
"$BT/apksigner" verify --verbose "$SAIDA"
"$BT/aapt" dump badging "$SAIDA"
ls -lh "$SAIDA"
echo "OK: $SAIDA"
