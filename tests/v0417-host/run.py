"""Reproduce this release's targeted regressions from a clean source archive.
Optional argument: the preserved V0.41.6 source ZIP, for old/new counterexamples.
Requires the documented Java/SDK/ECJ/JSON toolchain and Python fontTools.
"""
from pathlib import Path, PurePosixPath
import subprocess,sys,zipfile,shutil,os
root=Path(__file__).resolve().parents[2]
os.chdir(root)
before=Path(sys.argv[1]).resolve() if len(sys.argv)>1 else None
if before:
    target=root/'build/v0417-baseline-source'
    shutil.rmtree(target,ignore_errors=True);target.mkdir(parents=True)
    with zipfile.ZipFile(before) as archive:
        matches=[n[:-len('src/com/shwan/quotaglass/QueryClient.java')] for n in archive.namelist()
                 if n.endswith('/src/com/shwan/quotaglass/QueryClient.java')]
        if len(matches)!=1:raise ValueError('Expected one complete baseline project')
        prefix=matches[0]
        for name in archive.namelist():
            if not name.startswith(prefix):continue
            relative=PurePosixPath(name[len(prefix):])
            if not relative.parts or relative.parts[0] not in ('src','assets'):continue
            if '..' in relative.parts or relative.is_absolute():raise ValueError('Unsafe archive path')
            if name.endswith('/'):continue
            dest=target/str(relative);dest.parent.mkdir(parents=True,exist_ok=True)
            dest.write_bytes(archive.read(name))
commands=[['bash','build.sh'],['bash','tests/architecture-host/run.sh'],
          [sys.executable,'tests/n4-host/run.py'],[sys.executable,'tests/personalization-host/run.py'],
          [sys.executable,'tests/v0416-host/ui.py'],['bash','tests/records-ui-host/run.sh'],
          ['bash','tests/text-host/run.sh']]
for command in commands:subprocess.run(command,check=True)
for suite in ['platform','settings','slider','clock','restore_ui']:
    command=[sys.executable,f'tests/v0417-host/{suite}.py']
    if before:subprocess.run(command+['--baseline'],check=True)
    subprocess.run(command,check=True)
if before:subprocess.run([sys.executable,'tests/v0417-host/history_sql.py'],check=True)
subprocess.run(['bash','tests/history-host/run.sh'],check=True)
subprocess.run(['bash','tests/isolated.sh'],check=True)
print('PASS V0.41.7 targeted regression workflow; no device/OEM/GPU execution')
