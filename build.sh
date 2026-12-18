#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
BT="${BT:-${ANDROID_HOME:-}/build-tools/35.0.0}"
JAR="${JAR:-${ANDROID_HOME:-}/platforms/android-35/android.jar}"
ZX=libs/core-3.5.3.jar
D=build
rm -rf "$D"
mkdir -p "$D"/{classes,gen,dex}
"$BT/aapt2" compile --dir res -o "$D/res.zip"
"$BT/aapt2" link -o "$D/base.apk" -I "$JAR" --manifest AndroidManifest.xml --java "$D/gen" "$D/res.zip"
java com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -bootclasspath "$JAR" -cp "$ZX:$BT/core-lambda-stubs.jar" -d "$D/classes" $(find src "$D/gen" -name '*.java')
"$BT/d8" --min-api 30 --release --lib "$JAR" --output "$D/dex" $(find "$D/classes" -name '*.class') "$ZX"
zip -qj "$D/base.apk" "$D/dex/"*.dex
"$BT/zipalign" -p -f 4 "$D/base.apk" "$D/aligned.apk"
: "${KEYSTORE:?Set KEYSTORE to your private PKCS12 file}" "${KS_PASS:?Set KS_PASS first}"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass env:KS_PASS --out "$D/AnAn2FA-1.2.2.apk" "$D/aligned.apk"
"$BT/apksigner" verify --verbose "$D/AnAn2FA-1.2.2.apk"
