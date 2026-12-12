#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
python3 tests/ui-local/verify_excerpt.py
python3 tests/host_support.py
java -jar "${ECJ_JAR:-../toolchain/ecj.jar}" -encoding UTF-8 -source 17 -target 17 -proc:none -d build/ui-local tests/ui-local/*.java
if java -cp build/ui-local Baseline; then
 echo "FAIL: baseline must expose stale-animation bug"; exit 1
fi
java -cp build/ui-local Current
