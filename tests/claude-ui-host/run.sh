#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
python3 tests/claude-ui-host/generate.py
mkdir -p build/claude-ui-host
ECJ="${ECJ_JAR:-../toolchain/ecj.jar}"
JSON="${JSON_JAR:-../toolchain/json.jar}"
python3 tests/host_support.py
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "$JSON" -d build/claude-ui-host \
 $(find build/claude-ui-host-src -name '*.java') src/com/shwan/quotaglass/{ClaudeWebActivity,ClaudeMonitor,ClaudeHistoryStore,ActivityUsageFormat}.java src/com/shwan/quotaglass/core/*.java src/com/shwan/quotaglass/data/ClaudeWebParser.java tests/claude-ui-host/LifecycleTest.java
java -cp "build/claude-ui-host:$JSON" com.shwan.quotaglass.LifecycleTest
