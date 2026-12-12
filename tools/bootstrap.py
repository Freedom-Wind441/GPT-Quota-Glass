"""Pinned public build tools. Existing verified installations may be supplied by environment."""
from pathlib import Path
import hashlib,json,os,shutil,stat,sys,tempfile,urllib.request,zipfile
ROOT=Path(__file__).resolve().parents[1];CACHE=ROOT.parent/'toolchain';CACHE.mkdir(exist_ok=True)
def download(url,target,digest=None):
 target.parent.mkdir(parents=True,exist_ok=True)
 if not target.exists():
  temporary=target.with_suffix(target.suffix+'.download')
  with urllib.request.urlopen(url) as response,temporary.open('wb') as output:shutil.copyfileobj(response,output)
  temporary.replace(target)
 if digest and hashlib.sha256(target.read_bytes()).hexdigest()!=digest:raise SystemExit('Dependency hash mismatch: '+target.name)
 return target
def sdk_zip(url,key,subdir,target):
 if target.exists():return
 archive=download(url,CACHE/(key+'.zip'))
 with tempfile.TemporaryDirectory(dir=CACHE) as temp:
  with zipfile.ZipFile(archive) as source:source.extractall(temp)
  shutil.copytree(Path(temp)/subdir,target)
 if os.name!='nt':
  for file in target.rglob('*'):
   if file.is_file() and file.suffix in ('','.sh'):file.chmod(file.stat().st_mode|stat.S_IXUSR|stat.S_IXGRP)
platform='windows' if os.name=='nt' else 'linux'
if sys.platform=='darwin':platform='macosx'
sdk_zip('https://dl.google.com/android/repository/build-tools_r36_'+platform+'.zip','build-tools36-'+platform,'android-16',CACHE/'sdk/build-tools/36.0.0')
sdk_zip('https://dl.google.com/android/repository/platform-36_r02.zip','platform36','android-36',CACHE/'sdk/platforms/android-36')
manifest=json.loads((ROOT/'tools/dependencies.json').read_text(encoding='utf-8'))
for item in manifest:download(item['url'],ROOT.parent/item['path'],item['sha256'])
print('Pinned build/lint dependencies ready')
