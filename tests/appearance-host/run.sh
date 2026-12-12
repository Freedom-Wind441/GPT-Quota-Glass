#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
ECJ="${ECJ_JAR:-../toolchain/ecj.jar}"
mkdir -p build/appearance-host build/appearance-pure
python3 tests/host_support.py
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -d build/appearance-pure src/com/shwan/quotaglass/AppearancePolicy.java
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -d build/appearance-host \
 $(find tests/appearance-host/src -name '*.java') tests/safety-host/src/android/content/SharedPreferences.java \
 src/com/shwan/quotaglass/{AppearancePolicy,AppearancePreferences,AppearanceState,BackupConfig}.java \
 src/com/shwan/quotaglass/core/RefreshPolicy.java tests/appearance-host/AppearanceRegression.java
java -cp build/appearance-host com.shwan.quotaglass.AppearanceRegression
