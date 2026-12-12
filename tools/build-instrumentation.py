"""Compile/package the device-only suite. This command never implies it was executed."""
import importlib.util,json,os,shutil,zipfile
from pathlib import Path
spec=importlib.util.spec_from_file_location('quota_build',Path(__file__).with_name('build.py'));b=importlib.util.module_from_spec(spec);spec.loader.exec_module(b)
out=b.BUILD/'instrumentation';shutil.rmtree(out,ignore_errors=True);(out/'classes').mkdir(parents=True);(out/'generated').mkdir();(out/'dex').mkdir()
b.run([b.executable('aapt2'),'link','-o',out/'base.apk','--manifest','instrumentation/AndroidManifest.xml','-I',b.ANDROID,'--java',out/'generated'])
b.compile_java(list((b.ROOT/'instrumentation/src').rglob('*.java')),out/'classes',[b.BUILD/'classes',b.ANDROID,b.BT/'core-lambda-stubs.jar'],8,True)
with zipfile.ZipFile(out/'test-classes.jar','w',zipfile.ZIP_DEFLATED) as archive:
 for p in (out/'classes').rglob('*.class'):archive.write(p,p.relative_to(out/'classes'))
b.run([b.executable('d8'),'--lib',b.ANDROID,'--classpath',b.BUILD/'production-classes.jar','--min-api','31','--output',out/'dex',out/'test-classes.jar'])
shutil.copyfile(out/'base.apk',out/'unsigned.apk')
with zipfile.ZipFile(out/'unsigned.apk','a',zipfile.ZIP_DEFLATED) as archive:
 for p in (out/'dex').glob('*.dex'):archive.write(p,p.name)
b.run([b.executable('zipalign'),'-f','4',out/'unsigned.apk',out/'aligned.apk'])
store=os.environ.get('QUOTA_SIGNING_STORE')
if store:
 version=json.loads((b.BUILD/'version.json').read_text(encoding='utf-8'))['version']
 target=b.OUT/f'GPT-Quota-Glass-V{version}-native-audit.apk'
 b.run([b.executable('apksigner'),'sign','--ks',store,'--ks-key-alias',os.environ.get('QUOTA_SIGNING_ALIAS','quota'),'--ks-pass','env:QUOTA_SIGNING_PASSWORD','--out',target,out/'aligned.apk'])
 b.run([b.executable('apksigner'),'verify','--verbose',target])
print('PASS instrumentation compiled and packaged; device execution NOT performed')
