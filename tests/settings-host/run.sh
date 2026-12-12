#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
python3 tests/settings-host/generate.py
mkdir -p build/settings-host
ECJ="${ECJ_JAR:-../toolchain/ecj.jar}"
JSON="${JSON_JAR:-../toolchain/json.jar}"
python3 tests/host_support.py
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "$JSON" -d build/settings-host \
 src/com/shwan/quotaglass/ActivityUsageFormat.java \
  $(find build/settings-host-src -name '*.java') src/com/shwan/quotaglass/{AdaptiveSettingsRow,QuotaText,ThemeColors}.java \
  src/com/shwan/quotaglass/core/*.java tests/settings-host/SettingsTest.java
java -cp "build/settings-host:$JSON" com.shwan.quotaglass.SettingsTest
