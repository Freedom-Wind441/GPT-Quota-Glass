#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
python3 tests/gemini-ui-host/generate.py
mkdir -p build/gemini-ui-host
python3 tests/host_support.py
java -jar "${ECJ_JAR:-../toolchain/ecj.jar}" -encoding UTF-8 -source 8 -target 8 -proc:none \
 -classpath "${JSON_JAR:-../toolchain/json.jar}" -d build/gemini-ui-host \
 $(find build/gemini-ui-host-src -name '*.java') \
 src/com/shwan/quotaglass/GeminiWebActivity.java src/com/shwan/quotaglass/GeminiRefreshJob.java src/com/shwan/quotaglass/GeminiStore.java \
 src/com/shwan/quotaglass/core/GeminiReading.java src/com/shwan/quotaglass/data/GeminiWebParser.java \
 tests/gemini-ui-host/LifecycleTest.java tests/gemini-ui-host/RefreshJobTest.java
java -cp "build/gemini-ui-host:${JSON_JAR:-../toolchain/json.jar}" com.shwan.quotaglass.LifecycleTest "$@"
java -cp "build/gemini-ui-host:${JSON_JAR:-../toolchain/json.jar}" com.shwan.quotaglass.RefreshJobTest
