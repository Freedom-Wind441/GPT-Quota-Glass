#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
python3 tests/records-ui-host/generate.py
mkdir -p build/records-ui-host
ECJ="${ECJ_JAR:-../toolchain/ecj.jar}"
JSON="${JSON_JAR:-../toolchain/json.jar}"
python3 tests/host_support.py
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "$JSON" -d build/records-ui-host \
 src/com/shwan/quotaglass/ActivityUsageFormat.java \
 $(find build/records-ui-host-src -name '*.java') src/com/shwan/quotaglass/{QuotaHistoryChart,QuotaRecordsPage,ThemeColors,ColorPreferences,GlassLayout,GlassText,RecordsRangeSelector,GlassSegmentedControl,DockAppearance,GlassTransparency,DockSpring,SpringMotion,SwipeRoot,SwipePolicy}.java \
 src/com/shwan/quotaglass/core/*.java src/com/shwan/quotaglass/data/LegacyQuotaMapper.java tests/records-ui-host/RecordsUiTest.java
java -cp "build/records-ui-host:$JSON" com.shwan.quotaglass.RecordsUiTest
