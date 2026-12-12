#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/../.."
python3 tests/safety-host/generate.py
python3 tests/live-host/make-stubs.py
python3 tests/architecture-host/generate.py
ECJ="${ECJ_JAR:-../toolchain/ecj.jar}"
JSON="${JSON_JAR:-../toolchain/json.jar}"
mkdir -p build/architecture-host
python3 tests/host_support.py
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "$JSON" -d build/architecture-host $(find build/architecture-host-src -type d -name .rsync-tmp -prune -o -type f -name '*.java' -print) build/generated/com/shwan/quotaglass/R.java src/com/shwan/quotaglass/{ActivityUsageFormat,AppearancePolicy,AppearancePreferences,QueryClient,CodexQuotaProvider,CodexAccountBinding,AndroidQuotaCache,QueryState,UiQueryTask,QuotaText,Store,Vault,UsagePayload,BackupRestore,BackupConfig,FailureAdvice,Surfaces,LiveCapsule,LiveContent,NotificationContent,QuotaWidget,WidgetArt,WidgetAppearance,WidgetFonts,WidgetLayoutPolicy,ThemeColors,ColorPreferences,LowAlerts,AlertPolicy}.java src/com/shwan/quotaglass/{core,data,repository}/*.java tests/architecture-host/stubs/com/shwan/quotaglass/MiQuotaWidget.java tests/architecture-host/ArchitectureRegression.java tests/safety-host/src/com/shwan/quotaglass/HostSafety.java tests/android/{SafetyRegression,AccountBaselineRegression}.java tests/live-host/src/com/shwan/quotaglass/UiStrings.java tests/safety-host/src/com/shwan/quotaglass/QuotaHistoryStore.java
java -cp "build/architecture-host:$JSON" com.shwan.quotaglass.ArchitectureRegression
java -jar "$ECJ" -encoding UTF-8 -source 8 -target 8 -proc:none -classpath "build/architecture-host:$JSON" -d build/architecture-host tests/architecture-host/PlatformCompatibilityRegression.java
java -cp "build/architecture-host:$JSON" com.shwan.quotaglass.PlatformCompatibilityRegression
