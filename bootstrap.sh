#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")"
exec python3 -X utf8 tools/bootstrap.py "$@"
