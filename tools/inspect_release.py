"""Read-only signed artifact checks; no installation or device claims."""
from pathlib import Path
import hashlib,json,os,re,struct,subprocess,xml.etree.ElementTree as ET,zipfile,zlib
ROOT=Path(__file__).resolve().parents[1];os.chdir(ROOT)
SDK=Path(os.environ.get('ANDROID_SDK_ROOT',ROOT.parent/'toolchain/sdk')).resolve();BT=SDK/'build-tools/36.0.0'
manifest=ET.parse('AndroidManifest.xml').getroot();A='{http://schemas.android.com/apk/res/android}';version=manifest.get(A+'versionName');code=manifest.get(A+'versionCode')
apk=ROOT.parent/'deliverables'/('GPT-Quota-Glass-V'+version+'.apk')
def tool(name):return str(BT/(name+('.bat'if name=='apksigner'and os.name=='nt'else'.exe'if os.name=='nt'else'')))
cert=subprocess.check_output([tool('apksigner'),'verify','--verbose','--print-certs',str(apk)],text=True,encoding='utf-8')
expected='3d098f0dab0372eec4a5e9c63077d4ade5d38044ea7724b49c21e17a3f2c74b2';assert expected in cert
subprocess.run([tool('zipalign'),'-c','4',str(apk)],check=True)
badging=subprocess.check_output([tool('aapt2'),'dump','badging',str(apk)],text=True,encoding='utf-8')
assert "name='com.shwan.quotaglass'" in badging and "versionCode='"+code+"'" in badging and "versionName='"+version+"'" in badging
assert "minSdkVersion:'31'"in badging and"targetSdkVersion:'36'"in badging
with zipfile.ZipFile(apk)as archive:
 assert archive.testzip()is None
 for required in ['classes.dex','resources.arsc','AndroidManifest.xml','assets/ui-en.json','assets/ui-templates.txt','assets/gemini-dom.js','assets/gemini-usage.js']:assert required in archive.namelist(),required
 dex=archive.read('classes.dex');assert dex[:4]==b'dex\n'and struct.unpack_from('<I',dex,32)[0]==len(dex)
 assert hashlib.sha1(dex[32:]).digest()==dex[12:32] and zlib.adler32(dex[12:])&0xffffffff==struct.unpack_from('<I',dex,8)[0]
 for required in [b'AndroidPlatformSession',b'PlatformRegistry',b'GeminiSession',b'BackupEnvelope',b'ViewTreeState']:assert required in dex,required
 permissions=sorted(p.get(A+'name')for p in manifest.findall('uses-permission'))
 assert len(permissions)==6
 assert manifest.find('application').get(A+'dataExtractionRules')=='@xml/data_extraction_rules'
 files={}
 for folder in ['src','res','assets','libs']:
  for path in sorted((ROOT/folder).rglob('*')):
   if path.is_file():files[str(path.relative_to(ROOT))]=hashlib.sha256(path.read_bytes()).hexdigest()
 files['AndroidManifest.xml']=hashlib.sha256((ROOT/'AndroidManifest.xml').read_bytes()).hexdigest()
 result={'version':version,'version_code':int(code),'package':'com.shwan.quotaglass','apk_bytes':apk.stat().st_size,'apk_sha256':hashlib.sha256(apk.read_bytes()).hexdigest(),'certificate_sha256':expected,'signature_verified':True,'zipalign_verified':True,'dex_integrity_verified':True,'required_assets_present':True,'min_sdk':31,'target_sdk':36,'permissions':permissions,'source_state_sha256':hashlib.sha256(json.dumps(files,sort_keys=True).encode()).hexdigest(),'source_files':files,'device_execution':False,'remote_ci_execution':False}
 output=ROOT/'build/validation/artifact-inspection.json';output.write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
 (ROOT/'build/validation/signature.log').write_text(cert,encoding='utf-8');(ROOT/'build/validation/apk-badging.log').write_text(badging,encoding='utf-8')
 print('PASS signed APK identity, original certificate, alignment, DEX and assets')
 print(json.dumps({k:v for k,v in result.items()if k not in ['source_files','permissions']},ensure_ascii=False))
