#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
python3 tests/text-host/generate.py
mkdir -p build/text-host
ECJ="${ECJ_JAR:-../toolchain/ecj.jar}"
JSON="${JSON_JAR:-../toolchain/json.jar}"
python3 tests/host_support.py
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "$JSON" -d build/text-host \
 $(find build/text-host-src -name '*.java') src/com/shwan/quotaglass/{UiStrings,SystemTextMetrics}.java tests/text-host/TextTest.java
java -cp "build/text-host:$JSON" com.shwan.quotaglass.TextTest
