#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
python3 tests/host_support.py
java -jar "${ECJ_JAR:-../toolchain/ecj.jar}" -encoding UTF-8 -source 8 -target 8 -proc:none \
  -classpath build/ui-host -d build/ui-host \
  src/com/shwan/quotaglass/DockAppearance.java tests/DockAppearanceTest.java tests/v0476/DockFidelityTest.java
java -cp build/ui-host com.shwan.quotaglass.DockAppearanceTest
java -cp build/ui-host com.shwan.quotaglass.DockFidelityTest
