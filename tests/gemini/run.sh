#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
mkdir -p build/gemini-host
python3 tests/host_support.py
java -jar "${ECJ_JAR:-../toolchain/ecj.jar}" -encoding UTF-8 -source 8 -target 8 -proc:none \
  -classpath "${JSON_JAR:-../toolchain/json.jar}" -d build/gemini-host \
  src/com/shwan/quotaglass/core/GeminiReading.java \
  src/com/shwan/quotaglass/data/GeminiWebParser.java tests/gemini/GeminiParserTest.java \
  $(find tests/gemini/stubs -name '*.java') src/com/shwan/quotaglass/GeminiStore.java tests/gemini/GeminiStoreTest.java
java -cp "build/gemini-host:${JSON_JAR:-../toolchain/json.jar}" com.shwan.quotaglass.GeminiParserTest
java -cp "build/gemini-host:${JSON_JAR:-../toolchain/json.jar}" com.shwan.quotaglass.GeminiStoreTest
node tests/gemini/bridge.cjs
