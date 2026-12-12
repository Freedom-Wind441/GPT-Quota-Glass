#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
python3 tests/claude-host/generate.py
mkdir -p build/claude-host
ECJ="${ECJ_JAR:-../toolchain/ecj.jar}"; JSON="${JSON_JAR:-../toolchain/json.jar}"
python3 tests/host_support.py
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "$JSON" -d build/claude-host \
 $(find build/claude-host-src/android -name '*.java') $(find build/claude-host-src/com -name '*.java') \
 src/com/shwan/quotaglass/{ClaudeMonitor,ClaudeHistoryStore,ActivityUsageFormat,ClaudeResetJob}.java src/com/shwan/quotaglass/core/*.java src/com/shwan/quotaglass/data/ClaudeWebParser.java tests/claude-host/ClaudeMonitorTest.java tests/claude-host/ClaudeResetJobTest.java
java -cp "build/claude-host:$JSON" com.shwan.quotaglass.ClaudeMonitorTest
java -cp "build/claude-host:$JSON" com.shwan.quotaglass.ClaudeResetJobTest
