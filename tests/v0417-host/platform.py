"""Adversarial scheduling between two actual production statements; no production test hook.
--baseline reads the preserved V0.41.6 source from build/v0417-baseline-source.
The runner uses existing Android/HTTP recording adapters, not a device runtime.
"""
from pathlib import Path
import subprocess, sys, shutil
root = Path(__file__).resolve().parents[2]
baseline = '--baseline' in sys.argv
production = (root/'build/v0417-baseline-source' if baseline else root)/'src/com/shwan/quotaglass'
work = root/'build'/('v0417-platform-before' if baseline else 'v0417-platform')
shutil.rmtree(work, ignore_errors=True)
pkg = work/'src/com/shwan/quotaglass'; pkg.mkdir(parents=True)
query = (production/'QueryClient.java').read_text(encoding="utf-8")
marker = '            com.shwan.quotaglass.repository.QuotaRepository repo ='
assert query.count(marker) == 1
(pkg/'QueryClient.java').write_text(query.replace(marker, '            AuditHooks.admitted();\n'+marker), encoding="utf-8")
(pkg/'AuditHooks.java').write_text('''package com.shwan.quotaglass;
class AuditHooks {static Runnable afterAdmission; static void admitted(){Runnable r=afterAdmission;
afterAdmission=null;if(r!=null)r.run();}}
''', encoding="utf-8")
sources = list(pkg.glob('*.java')) + [production/(n+'.java') for n in
        ['AndroidQuotaCache', 'LowAlerts', 'ConsumptionAlerts', 'Store', 'MonitorRuntime']]
sources += [root/'tests/v0417-host/PlatformAudit.java']
cp = ':'.join(map(str, [root/'build/n4-host', root/'build/architecture-host', root.parent/'toolchain/json.jar']))
classes = work/'classes'; classes.mkdir()
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8',
    '-proc:none','-classpath',cp,'-d',str(classes),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(classes)+':'+cp,'com.shwan.quotaglass.PlatformAudit',
    *(['baseline'] if baseline else [])],check=True)
