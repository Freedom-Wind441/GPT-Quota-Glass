#!/bin/bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
python3 tests/safety-host/generate.py
mkdir -p build/safety-host build/safety-baseline
ECJ="${ECJ_JAR:-../toolchain/ecj.jar}"
JSON="${JSON_JAR:-../toolchain/json.jar}"
python3 tests/host_support.py
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "$JSON" -d build/safety-host $(find tests/safety-host/src -name '*.java') src/com/shwan/quotaglass/{ActivityUsageFormat,AppearancePolicy,AppearancePreferences,QuotaText,QueryState,AndroidQuotaCache,UiQueryTask,Store,Vault,QueryClient,CodexQuotaProvider,CodexAccountBinding,UsagePayload,FailureAdvice,BackupConfig,BackupRestore}.java src/com/shwan/quotaglass/repository/*.java src/com/shwan/quotaglass/core/*.java src/com/shwan/quotaglass/data/*.java tests/architecture-host/stubs/com/shwan/quotaglass/MiQuotaWidget.java tests/android/SafetyRegression.java tests/android/AccountBaselineRegression.java tests/android/JwtHeaderRegression.java
java -cp "build/safety-host:$JSON" com.shwan.quotaglass.HostSafety
java -cp "build/safety-host:$JSON" com.shwan.quotaglass.JwtHeaderRegression
