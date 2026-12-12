#!/usr/bin/env bash
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/.."
QUOTA_ISOLATED="$(mktemp -d)"
mkdir -p "$QUOTA_ISOLATED/src/com/shwan/quotaglass" "$QUOTA_ISOLATED/tests" "$QUOTA_ISOLATED/deps"
cp -R src/com/shwan/quotaglass/{core,data,repository} "$QUOTA_ISOLATED/src/com/shwan/quotaglass/"
cp src/com/shwan/quotaglass/UsagePayload.java "$QUOTA_ISOLATED/src/com/shwan/quotaglass/"
cp tests/{core.sh,check_boundaries.py,CoreTest.java,ConsumptionMonitorTest.java,N4Phase2Test.java,HistoryTest.java,AnalysisTest.java,PlanUsageTest.java,ActivityUsageTest.java,RepositoryTest.java,LegacyUsagePayload.java,ProviderDifferenceTest.java} "$QUOTA_ISOLATED/tests/"
cp "${JSON_JAR:-../toolchain/json.jar}" "$QUOTA_ISOLATED/deps/json.jar"
cp "${ECJ_JAR:-../toolchain/ecj.jar}" "$QUOTA_ISOLATED/deps/ecj.jar"
mkdir -p "$QUOTA_ISOLATED/tests/v0422"
cp tests/v0422/plan-history.synthetic.json "$QUOTA_ISOLATED/tests/v0422/"
# No Android source tree or SDK is copied. Independent JSON and ECJ are the only dependencies.
env -u ANDROID_SDK_ROOT ECJ_JAR="$QUOTA_ISOLATED/deps/ecj.jar" JSON_JAR="$QUOTA_ISOLATED/deps/json.jar" bash "$QUOTA_ISOLATED/tests/core.sh"
cp "$QUOTA_ISOLATED/build/"*.jar build/
python3 - "$QUOTA_ISOLATED" <<'PY'
import sys,zipfile
from pathlib import Path
r=Path(sys.argv[1]);assert not list(r.rglob('android.jar'))
assert all('android.' not in p.read_text() for p in (r/'src').rglob('*.java'))
with zipfile.ZipFile('build/quota-pure-reproducible.zip','w',zipfile.ZIP_DEFLATED) as z:
 for p in r.rglob('*'):
  if p.is_file() and not str(p.relative_to(r)).startswith('build/core-host'):z.write(p,p.relative_to(r))
print('PASS isolated copy: Android sources/SDK absent; jars and runnable bundle produced')
PY
rm -rf "$QUOTA_ISOLATED"
