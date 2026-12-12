"""Isolated host risk checks. Each legacy generator writes only inside its disposable copy.
Framework adapters and CPU Skia results are not Android device acceptance.
"""
from pathlib import Path
import hashlib,json,os,shutil,subprocess,sys,tempfile,time
root=Path(__file__).resolve().parents[1]
logs=root/'build/validation';logs.mkdir(parents=True,exist_ok=True)
env=os.environ.copy();env['PYTHONUTF8']='1';env['PYTHONIOENCODING']='utf-8'
env.setdefault('ANDROID_SDK_ROOT',str((root.parent/'toolchain/sdk').resolve()))
env.setdefault('ECJ_JAR',str((root.parent/'toolchain/ecj.jar').resolve()))
env.setdefault('JSON_JAR',str((root.parent/'toolchain/json.jar').resolve()))
commands=[
 ['bash','tests/gemini/run.sh'],
 ['bash','tests/gemini-ui-host/run.sh'],
 ['python3','tests/v0480/gemini_entry.py'],
 ['python3','tests/verify_resources.py'],['python3','tests/verify_serif_font.py'],
 *[['bash',x] for x in ['tests/history-host/run.sh','tests/claude-host/run.sh','tests/claude-ui-host/run.sh','tests/host.sh','tests/appearance-host/run.sh','tests/settings-host/run.sh','tests/text-host/run.sh','tests/live.sh','tests/safety-host/run.sh','tests/preview-local/run.sh']],
 ['bash','tests/architecture-host/run.sh'],['python3','tests/n4-host/run.py'],['python3','tests/v0435/run.py'],['bash','tests/v0443/run.sh'],
 ['bash','tests/mi-snapshot-host.sh'],['python3','tests/verify_widget_contract.py'],['python3','tests/verify_widget_material.py'],['python3','tests/v04410/dispersion.py'],
 ['python3','tests/v0477/scroll-title.py'],['python3','tests/v0476/dialog-host.py'],['bash','tests/v0476/dock-run.sh'],['python3','tests/verify_glass_paint.py'],['python3','tests/v04710/orb.py'],['python3','tests/v04711/oobe.py'],['python3','tests/v04712/spring.py'],['python3','tests/v04214/run-dock.py']]
def digest_tree():
 return {str(p.relative_to(root)):hashlib.sha256(p.read_bytes()).hexdigest() for folder in ['src','res','assets','tests','docs'] for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts}
def clone(source,target):
 shutil.copytree(source,target,ignore=shutil.ignore_patterns('.git','build','__pycache__','*.apk','*.p12','*.jks','RECOVERY-STATUS*'))
 (target/'build').mkdir()
 shutil.copytree(root/'build/generated',target/'build/generated')
before=digest_tree();results=[]
with tempfile.TemporaryDirectory(prefix='quota-risk-') as workspace:
 workspace=Path(workspace);(workspace/'toolchain').symlink_to((root.parent/'toolchain').resolve(),target_is_directory=True)
 seed=workspace/'seed';clone(root,seed)
 for dependency in ['tests/host.sh','tests/architecture-host/run.sh']:
  with (logs/('seed_'+dependency.replace('/','_')+'.log')).open('w',encoding='utf-8') as output:
   subprocess.run(['bash',dependency],cwd=seed,env=env,stdout=output,stderr=subprocess.STDOUT,check=True,timeout=180)
 # Every suite gets the same clean adapters/classes, including explicit dependency products.
 for index,cmd in enumerate(commands):
  name=cmd[1].replace('/','_');start=time.monotonic();case=workspace/'case'
  shutil.copytree(seed,case,ignore=shutil.ignore_patterns('__pycache__'))
  with (logs/(name+'.log')).open('w',encoding='utf-8') as output:
   try:code=subprocess.run(cmd,cwd=case,env=env,stdout=output,stderr=subprocess.STDOUT,timeout=240).returncode
   except subprocess.TimeoutExpired:code=124
  results.append({'command':' '.join(cmd),'exit_code':code,'seconds':round(time.monotonic()-start,2),'log':name+'.log','environment':'host adapters / CPU; isolated generated tree'})
  (logs/'results.json').write_text(json.dumps(results,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
  print(('PASS'if code==0 else'FAIL')+' '+' '.join(cmd),flush=True)
  shutil.rmtree(case)
after=digest_tree();assert before==after,'Host checks changed source/assets/tests/docs'
failed=[r for r in results if r['exit_code']]
print('Host risk commands:',len(results),'Failed:',len(failed),'Source tree unchanged',flush=True)
sys.exit(bool(failed))
