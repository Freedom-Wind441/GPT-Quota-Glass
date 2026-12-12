$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '../..')
function Assert-TextExit { if ($LASTEXITCODE -ne 0) { throw "Text command failed: $LASTEXITCODE" } }
$env:PYTHONPATH = [IO.Path]::GetFullPath('build/python-packages')
py -X utf8 tests/verify_serif_font.py; Assert-TextExit
py -X utf8 tests/text-host/generate.py; Assert-TextExit
New-Item -ItemType Directory -Path build/v0420-text -Force | Out-Null
$quotaTextSources = @(Get-ChildItem build/text-host-src -Recurse -Filter '*.java' | ForEach-Object FullName)
$quotaTextSources += @('src/com/shwan/quotaglass/UiStrings.java','src/com/shwan/quotaglass/SystemTextMetrics.java','tests/text-host/TextTest.java')
$quotaJavaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Split-Path (Split-Path (Get-Command javac -ErrorAction Stop).Source -Parent) -Parent }
$quotaJson = if ($env:JSON_JAR) { $env:JSON_JAR } else { 'build/tools/json.jar' }
& "$quotaJavaHome/bin/javac.exe" --release 8 -Xlint:-options -encoding UTF-8 -cp $quotaJson -d build/v0420-text $quotaTextSources; Assert-TextExit
& "$quotaJavaHome/bin/java.exe" -cp "build/v0420-text;$quotaJson" com.shwan.quotaglass.TextTest; Assert-TextExit
