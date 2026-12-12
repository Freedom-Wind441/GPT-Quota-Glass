$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$env:PYTHONUTF8 = '1'
& python -X utf8 tools/bootstrap.py @args
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
