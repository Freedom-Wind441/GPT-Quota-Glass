#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
python3 tests/host_support.py
java -jar "${ECJ_JAR:-../toolchain/ecj.jar}" -encoding UTF-8 -source 8 -target 8 -proc:none -d build/preview-local $(find tests/preview-local/src -name '*.java') src/com/shwan/quotaglass/LivePreview.java
java -cp build/preview-local com.shwan.quotaglass.PreviewTest
