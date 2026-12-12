#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
python3 tests/history-chart-host/generate.py
mkdir -p build/history-chart-host
ECJ="${ECJ_JAR:-../toolchain/ecj.jar}"
JSON="${JSON_JAR:-../toolchain/json.jar}"
python3 tests/host_support.py
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "$JSON" -d build/history-chart-host \
  $(find build/history-chart-host-src -name '*.java') src/com/shwan/quotaglass/{QuotaHistoryChart,QuotaRecordsPage,ActivityUsageFormat,ThemeColors,ColorPreferences,GlassLayout}.java \
  src/com/shwan/quotaglass/core/*.java src/com/shwan/quotaglass/data/LegacyQuotaMapper.java tests/history-chart-host/ChartTest.java
java -cp "build/history-chart-host:$JSON" com.shwan.quotaglass.ChartTest
