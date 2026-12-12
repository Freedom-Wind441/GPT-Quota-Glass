#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
bash tests/architecture-host/run.sh
python3 tests/host_support.py
java -jar ../toolchain/ecj.jar -encoding UTF-8 -source 8 -target 8 -proc:none -classpath build/architecture-host:../toolchain/json.jar -d build/architecture-host tests/v0440/HyperOsTest.java tests/v0440/PublicationTest.java tests/v0440/CapabilityTest.java
java -cp build/architecture-host:../toolchain/json.jar com.shwan.quotaglass.HyperOsTest
java -cp build/architecture-host:../toolchain/json.jar com.shwan.quotaglass.PublicationTest
java -cp build/architecture-host:../toolchain/json.jar com.shwan.quotaglass.CapabilityTest
java -jar ../toolchain/ecj.jar -encoding UTF-8 -source 8 -target 8 -proc:none -classpath build/architecture-host -d build/architecture-host tests/v0440/ThemeTrackTest.java
java -cp build/architecture-host com.shwan.quotaglass.ThemeTrackTest
