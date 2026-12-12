#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
bash tests/v0442/run.sh
python3 tests/v0443/generate.py
mkdir -p build/shizuku-test
python3 tests/host_support.py
java -jar ../toolchain/ecj.jar -encoding UTF-8 -source 8 -target 8 -proc:none -classpath build/architecture-host:../toolchain/json.jar -d build/shizuku-test $(find tests/v0443/src build/shizuku-test-src -name '*.java') src/com/shwan/quotaglass/HyperOsShizuku.java src/com/shwan/quotaglass/HyperOsValidationWindow.java tests/v0443/ValidationWindowTest.java
java -cp build/shizuku-test:build/architecture-host:../toolchain/json.jar com.shwan.quotaglass.ValidationWindowTest
java -cp build/shizuku-test:build/architecture-host:../toolchain/json.jar com.shwan.quotaglass.ShizukuBackendTest
