#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/.."
mkdir -p build/mi-snapshot-host
python3 tests/host_support.py
java -jar "${ECJ_JAR:-../toolchain/ecj.jar}" -encoding UTF-8 -source 8 -target 8 -proc:none -d build/mi-snapshot-host src/com/shwan/quotaglass/MiWidgetSnapshot.java tests/v04411/MiWidgetSnapshotTest.java
java -cp build/mi-snapshot-host com.shwan.quotaglass.MiWidgetSnapshotTest
