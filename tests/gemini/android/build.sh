#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../../.."
SDK="${ANDROID_SDK_ROOT:-../toolchain/sdk}"
BT="$SDK/build-tools/36.0.0"
JAR="$SDK/platforms/android-36/android.jar"
mkdir -p build/gemini-device/classes build/gemini-device/dex
"$BT/aapt2" link -o build/gemini-device/base.apk --manifest tests/gemini/android/AndroidManifest.xml -I "$JAR"
python3 tests/host_support.py
java -jar "${ECJ_JAR:-../toolchain/ecj.jar}" -encoding UTF-8 -source 8 -target 8 -proc:none -bootclasspath "$JAR" \
    -classpath "$JAR:build/classes:$BT/core-lambda-stubs.jar" -d build/gemini-device/classes tests/gemini/android/GeminiDeviceRegression.java
find build/gemini-device/classes -name '*.class' > build/gemini-device/classes.list
"$BT/d8" --lib "$JAR" --min-api 31 --output build/gemini-device/dex @build/gemini-device/classes.list
cp build/gemini-device/base.apk build/gemini-device/unsigned.apk
(cd build/gemini-device/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/gemini-device/unsigned.apk build/gemini-device/aligned.apk
"$BT/apksigner" sign --ks "${QUOTA_SIGNING_STORE:?Set original store}" --ks-key-alias quota \
    --ks-pass env:QUOTA_SIGNING_PASSWORD --v4-signing-enabled false --out build/gemini-device/test.apk build/gemini-device/aligned.apk
