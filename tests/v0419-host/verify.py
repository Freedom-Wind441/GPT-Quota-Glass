"""Current developer-preview verification entry. Does not invoke emulator, ADB or real accounts."""
from pathlib import Path
import subprocess,sys,os,json
root=Path(__file__).resolve().parents[2];os.chdir(root)
logs=root/'build/v0419-verification';logs.mkdir(parents=True,exist_ok=True)
commands=[('build',['bash','build.sh']),
 ('architecture',['bash','tests/architecture-host/run.sh']),
 ('n4',[sys.executable,'tests/n4-host/run.py']),
 ('personalization',[sys.executable,'tests/personalization-host/run.py']),
 ('settings-ui',[sys.executable,'tests/v0416-host/ui.py']),
 ('contracts',[sys.executable,'tests/v0418-host/run.py']),
 ('probe',[sys.executable,'tests/v0418-host/probe.py']),
 ('rom-process',[sys.executable,'tests/v0419-host/probe.py']),
 ('query-coordination',[sys.executable,'tests/v0416-host/platform.py']),
 ('query-recovery',[sys.executable,'tests/v0414-host/run.py']),
 ('scheduler',[sys.executable,'tests/verify_v0396.py']),
 ('queued-jobs',[sys.executable,'tests/v0416-host/schedule.py']),
 ('records',['bash','tests/records-ui-host/run.sh']),
 ('history',['bash','tests/history-host/run.sh']),
 ('text',['bash','tests/text-host/run.sh']),
 ('settings-layout',['bash','tests/settings-host/run.sh']),
 ('isolated',['bash','tests/isolated.sh'])]
for suite in ['platform','settings','slider','clock','restore_ui']:
    commands.append(('v0417-'+suite,[sys.executable,f'tests/v0417-host/{suite}.py']))
sdk=Path(os.environ.get('ANDROID_SDK_ROOT',str(root.parent/'toolchain/sdk')))
ecj=os.environ.get('ECJ_JAR',str(root.parent/'toolchain/ecj.jar'))
commands.append(('public-example',['java','-jar',ecj,'-source','8','-target','8','-proc:none',
    '-classpath',str(root/'build/classes')+':'+str(sdk/'platforms/android-36/android.jar'),
    '-d',str(root/'build/developer-examples'),str(root/'examples/RemainingFeature.java')]))
summary=[]
for name,command in commands:
    with (logs/(name+'.log')).open('w', encoding="utf-8") as stream:
        result=subprocess.run(command,stdout=stream,stderr=subprocess.STDOUT)
    summary.append({'suite':name,'exit':result.returncode})
    (logs/'summary.json').write_text(json.dumps(summary,indent=2), encoding="utf-8")
    print(name,result.returncode,flush=True)
    if result.returncode:raise SystemExit(result.returncode)
print('PASS current verification; host adapters and production build, no device/OEM acceptance')
