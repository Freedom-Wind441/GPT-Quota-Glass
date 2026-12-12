$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '../..')
function Assert-CoreExit { if ($LASTEXITCODE -ne 0) { throw "Independent Core command failed: $LASTEXITCODE" } }
py -X utf8 tests/check_boundaries.py; Assert-CoreExit
$quotaJavaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Split-Path (Split-Path (Get-Command javac -ErrorAction Stop).Source -Parent) -Parent }
$quotaJson = if ($env:JSON_JAR) { $env:JSON_JAR } else { 'build/tools/json.jar' }
New-Item -ItemType Directory -Path build/v0420-independent -Force | Out-Null
$quotaCoreSources = @(Get-ChildItem src/com/shwan/quotaglass/core,src/com/shwan/quotaglass/repository,src/com/shwan/quotaglass/data -Filter '*.java' | ForEach-Object FullName)
$quotaCoreSources += @('src/com/shwan/quotaglass/UsagePayload.java','tests/CoreTest.java','tests/RepositoryTest.java','tests/HistoryTest.java','tests/AnalysisTest.java','tests/PlanUsageTest.java','tests/ActivityUsageTest.java','tests/ConsumptionMonitorTest.java','tests/N4Phase2Test.java','tests/ProviderDifferenceTest.java','tests/LegacyUsagePayload.java','tests/UsagePayloadTest.java')
& "$quotaJavaHome/bin/javac.exe" --release 8 -Xlint:-options -encoding UTF-8 -cp $quotaJson -d build/v0420-independent $quotaCoreSources; Assert-CoreExit
foreach ($quotaTest in @('CoreTest','RepositoryTest','HistoryTest','AnalysisTest','PlanUsageTest','ActivityUsageTest','ConsumptionMonitorTest','N4Phase2Test','ProviderDifferenceTest','UsagePayloadTest')) {
    & "$quotaJavaHome/bin/java.exe" -cp "build/v0420-independent;$quotaJson" $quotaTest; Assert-CoreExit
}
