#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/.."
python3 tests/host_support.py
java -jar "${ECJ_JAR:-../toolchain/ecj.jar}" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "${JSON_JAR:-../toolchain/json.jar}" -d build/ui-host \
 $(find tests/ui-host/src -name '*.java') tests/architecture-host/stubs/com/shwan/quotaglass/MiQuotaWidget.java \
 src/com/shwan/quotaglass/{ActivityUsageFormat,QuotaText,QueryState,Store,ThemeColors,ButtonPalette,ColorPreferences,QuotaMeter,WidgetArt,AlertPolicy,WidgetLayoutPolicy,NotificationContent}.java \
 src/com/shwan/quotaglass/repository/*.java src/com/shwan/quotaglass/core/*.java src/com/shwan/quotaglass/data/*.java
for test in UiLogicTest MeterTest V12Test V22Test LegacyBridgeTest WidgetArtTest BrightnessTest ThemeBrightnessRegression ButtonPaletteRegression BrightnessFidelityRegression; do
 java -cp "build/ui-host:${JSON_JAR:-../toolchain/json.jar}" com.shwan.quotaglass.$test
done
# V21Test's historical layout assertions already fail on V0.36. Current WidgetLayoutPolicyTest runs in build.sh.
