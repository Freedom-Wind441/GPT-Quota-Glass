$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$env:PYTHONUTF8 = '1'
$env:PYTHONIOENCODING = 'utf-8'
& python -X utf8 tools/build.py @args
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
