#!/bin/bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/.."
python3 tests/live-host/make-stubs.py
mkdir -p build/live-host
python3 tests/host_support.py
java -jar "${ECJ_JAR:-../toolchain/ecj.jar}" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "${JSON_JAR:-../toolchain/json.jar}" -d build/live-host $(find tests/live-host/src -name '*.java') src/com/shwan/quotaglass/{ActivityUsageFormat,QuotaText,QueryState,Store,LiveContent,LiveCapsule}.java src/com/shwan/quotaglass/repository/*.java src/com/shwan/quotaglass/core/*.java src/com/shwan/quotaglass/data/*.java
java -cp "build/live-host:${JSON_JAR:-../toolchain/json.jar}" com.shwan.quotaglass.LiveRegression
