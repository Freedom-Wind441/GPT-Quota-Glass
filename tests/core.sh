#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/.."
ECJ="${ECJ_JAR:-../toolchain/ecj.jar}"
JSON="${JSON_JAR:-../toolchain/json.jar}"
python3 tests/check_boundaries.py
rm -rf build/core-host
mkdir -p build/core-host
# Android SDK, Android stubs and the application classes are deliberately absent.
python3 tests/host_support.py
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "$JSON" -d build/core-host \
  src/com/shwan/quotaglass/repository/*.java src/com/shwan/quotaglass/core/*.java src/com/shwan/quotaglass/data/*.java \
  src/com/shwan/quotaglass/UsagePayload.java tests/ConsumptionMonitorTest.java tests/N4Phase2Test.java tests/HistoryTest.java tests/AnalysisTest.java tests/CoreTest.java tests/RepositoryTest.java tests/LegacyUsagePayload.java tests/ProviderDifferenceTest.java tests/PlanUsageTest.java tests/ActivityUsageTest.java tests/PlatformBoundaryTest.java tests/ClaudeStatusParserTest.java tests/ClaudeWebParserTest.java tests/PlatformSelectionTest.java tests/ClaudeReadingTest.java tests/ClaudeHomeStateTest.java tests/ClaudeSessionFenceTest.java tests/QuotaHomeLayoutTest.java tests/ClaudeRecoveryPolicyTest.java tests/ClaudeHistoryKeyTest.java tests/ClaudeHistoryBatchTest.java src/com/shwan/quotaglass/CodexQuotaProvider.java tests/v0451/CodexQuotaProviderTest.java
java -cp "build/core-host:$JSON" ConsumptionMonitorTest
java -cp "build/core-host:$JSON" N4Phase2Test
java -cp "build/core-host:$JSON" HistoryTest
java -cp "build/core-host:$JSON" AnalysisTest
java -cp "build/core-host:$JSON" PlanUsageTest
java -cp "build/core-host:$JSON" ActivityUsageTest
java -cp "build/core-host:$JSON" PlatformBoundaryTest
java -cp "build/core-host:$JSON" ClaudeStatusParserTest
java -cp "build/core-host:$JSON" ClaudeWebParserTest
java -cp "build/core-host:$JSON" PlatformSelectionTest
java -cp "build/core-host:$JSON" ClaudeReadingTest
java -cp "build/core-host:$JSON" ClaudeHomeStateTest
java -cp "build/core-host:$JSON" ClaudeSessionFenceTest
java -cp "build/core-host:$JSON" QuotaHomeLayoutTest
java -cp "build/core-host:$JSON" ClaudeRecoveryPolicyTest
java -cp "build/core-host:$JSON" ClaudeHistoryKeyTest
java -cp "build/core-host:$JSON" ClaudeHistoryBatchTest
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "build/core-host:$JSON" -d build/core-host src/com/shwan/quotaglass/ClaudeWebTransport.java tests/ClaudeTransportTest.java
java -cp "build/core-host:$JSON" com.shwan.quotaglass.ClaudeTransportTest
java -cp "build/core-host:$JSON" com.shwan.quotaglass.CodexQuotaProviderTest
java -cp "build/core-host:$JSON" CoreTest
java -cp "build/core-host:$JSON" RepositoryTest
java -cp "build/core-host:$JSON" ProviderDifferenceTest
python3 - <<'JARS'
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
root=Path('build/core-host')
for name,layers in [('quota-core-repository.jar',['core','repository']),('quota-data.jar',['data'])]:
 with ZipFile('build/'+name,'w',ZIP_DEFLATED) as z:
  for layer in layers:
   for p in (root/'com/shwan/quotaglass'/layer).rglob('*.class'):z.write(p,p.relative_to(root))
 print('Built independent '+name)
JARS
