#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
SDK="${ANDROID_SDK_ROOT:?Set ANDROID_SDK_ROOT}"
ECJ="${ECJ_JAR:?Set ECJ_JAR}"
BT="$SDK/build-tools/36.0.0"
JAR="$SDK/platforms/android-36/android.jar"
mkdir -p build/ui-test/classes build/ui-test/dex
"$BT/aapt2" link -o build/ui-test/base.apk --manifest tests/android/AndroidManifest.xml -I "$JAR"
python3 tests/host_support.py
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -bootclasspath "$JAR" -classpath "$JAR:build/classes:$BT/core-lambda-stubs.jar" -d build/ui-test/classes tests/android/ThreeFixesRegression.java tests/android/GlassPerformance.java tests/android/GlassRegression.java tests/android/GlassUpgradeFixture.java tests/android/UiBugRegression.java tests/android/AccountBaselineRegression.java tests/android/SafetyRegression.java tests/android/ScrollChromeRegression.java tests/android/InteractionRegression.java tests/android/UiRegression.java tests/android/UiEnglishRegression.java tests/android/WidgetResizeRegression.java tests/android/LiveRegression.java
find build/ui-test/classes -name '*.class' > build/ui-test/classes.list
"$BT/d8" --lib "$JAR" --min-api 31 --output build/ui-test/dex @build/ui-test/classes.list
cp build/ui-test/base.apk build/ui-test/unsigned.apk
(cd build/ui-test/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/ui-test/unsigned.apk build/ui-test/aligned.apk
"$BT/apksigner" sign --ks "${QUOTA_SIGNING_STORE:?Set original signing store}" --ks-key-alias "${QUOTA_SIGNING_ALIAS:-quota}" --ks-pass env:QUOTA_SIGNING_PASSWORD --out build/ui-test/test.apk build/ui-test/aligned.apk
