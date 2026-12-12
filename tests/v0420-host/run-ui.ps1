$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '../..')
function Assert-UiExit { if ($LASTEXITCODE -ne 0) { throw "UI host command failed: $LASTEXITCODE" } }
py -X utf8 tests/v0420-host/generate.py; Assert-UiExit
New-Item -ItemType Directory -Path build/v0420-ui -Force | Out-Null
$quotaPackage = 'src/com/shwan/quotaglass'
$quotaUiSources = @(Get-ChildItem build/v0420-ui-src -Recurse -Filter '*.java' | ForEach-Object FullName)
$quotaUiSources += @('QuotaHistoryChart','QuotaRecordsPage','QuotaAnalysisChart','QuotaAnalysisPage','PlanUsagePage','AccountUsagePage','ActivityUsagePage','ActivityUsageChart','ActivityUsageFormat','ThemeColors','ColorPreferences','GlassLayout','GlassText','RecordsRangeSelector','GlassSegmentedControl','DockAppearance','GlassTransparency','DockSpring','SwipeRoot','SwipePolicy') | ForEach-Object { "$quotaPackage/$_.java" }
$quotaUiSources += @(Get-ChildItem "$quotaPackage/core" -Filter '*.java' | ForEach-Object FullName)
$quotaUiSources += @("$quotaPackage/data/LegacyQuotaMapper.java",'tests/records-ui-host/RecordsUiTest.java','tests/v0420-host/AnalysisUiTest.java','tests/v0422/PlanUsageUiTest.java',"$quotaPackage/data/PlanUsageParser.java","$quotaPackage/data/ActivityUsageParser.java",'tests/v0423/ActivityUsageUiTest.java')
$quotaJavaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Split-Path (Split-Path (Get-Command javac -ErrorAction Stop).Source -Parent) -Parent }
$quotaJson = if ($env:JSON_JAR) { $env:JSON_JAR } else { 'build/tools/json.jar' }
& "$quotaJavaHome/bin/javac.exe" --release 8 -Xlint:-options -encoding UTF-8 -cp $quotaJson -d build/v0420-ui $quotaUiSources; Assert-UiExit
& "$quotaJavaHome/bin/java.exe" -cp "build/v0420-ui;$quotaJson" com.shwan.quotaglass.RecordsUiTest; Assert-UiExit
& "$quotaJavaHome/bin/java.exe" -cp "build/v0420-ui;$quotaJson" com.shwan.quotaglass.AnalysisUiTest; Assert-UiExit

& "$quotaJavaHome/bin/java.exe" -cp "build/v0420-ui;$quotaJson" com.shwan.quotaglass.PlanUsageUiTest; Assert-UiExit

& "$quotaJavaHome/bin/java.exe" -cp "build/v0420-ui;$quotaJson" com.shwan.quotaglass.ActivityUsageUiTest; Assert-UiExit
