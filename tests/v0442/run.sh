#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
bash tests/v0441/run.sh
python3 tests/host_support.py
java -jar ../toolchain/ecj.jar -encoding UTF-8 -source 8 -target 8 -proc:none -classpath build/architecture-host:../toolchain/json.jar -d build/architecture-host tests/v0442/HyperOsEvidenceTest.java
java -cp build/architecture-host:../toolchain/json.jar com.shwan.quotaglass.HyperOsEvidenceTest
