#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
python3 tests/history-host/generate.py
mkdir -p build/history-host
ECJ="${ECJ_JAR:-../toolchain/ecj.jar}"
JSON="${JSON_JAR:-../toolchain/json.jar}"
python3 tests/host_support.py
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "$JSON" -d build/history-host \
 src/com/shwan/quotaglass/ActivityUsageFormat.java \
  $(find build/history-host-src -name '*.java') src/com/shwan/quotaglass/{QuotaHistoryStore,ClaudeHistoryStore,AndroidQuotaCache,QueryState,Store,Vault,QuotaText,CodexAccountBinding}.java \
  src/com/shwan/quotaglass/{core,data,repository}/*.java tests/architecture-host/stubs/com/shwan/quotaglass/MiQuotaWidget.java tests/history-host/{StorageTest,ClaudeHistoryStoreTest}.java tests/v0452/{HistoryPartitionTest,AccountBoundaryTest,AccountBindingTest}.java
java -cp "build/history-host:$JSON" com.shwan.quotaglass.StorageTest

java -cp "build/history-host:$JSON" com.shwan.quotaglass.AccountBoundaryTest
java -cp "build/history-host:$JSON" com.shwan.quotaglass.HistoryPartitionTest

java -cp "build/history-host:$JSON" com.shwan.quotaglass.AccountBindingTest
java -cp "build/history-host:$JSON" com.shwan.quotaglass.ClaudeHistoryStoreTest
