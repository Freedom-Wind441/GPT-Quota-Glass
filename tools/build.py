#!/usr/bin/env python3
"""The only production build plan; Bash, PowerShell and CI call this file."""
from pathlib import Path
import json,os,shutil,subprocess,sys,zipfile,xml.etree.ElementTree as ET
ROOT=Path(__file__).resolve().parents[1]
os.chdir(ROOT)
ENV=os.environ.copy();ENV['PYTHONUTF8']='1';ENV['PYTHONIOENCODING']='utf-8'
SDK=Path(ENV.get('ANDROID_SDK_ROOT',ROOT.parent/'toolchain/sdk')).resolve()
ECJ=Path(ENV.get('ECJ_JAR',ROOT.parent/'toolchain/ecj.jar')).resolve()
JSON=Path(ENV.get('JSON_JAR',ROOT.parent/'toolchain/json.jar')).resolve()
BT=SDK/'build-tools/36.0.0';ANDROID=SDK/'platforms/android-36/android.jar'
BUILD=ROOT/'build';OUT=ROOT.parent/'deliverables'
EXT='.exe' if os.name=='nt' else ''
JAVA=str(Path(ENV['JAVA_HOME'])/'bin'/('java'+EXT)) if ENV.get('JAVA_HOME') else 'java'
def run(command):
    subprocess.run([str(x) for x in command],cwd=ROOT,env=ENV,check=True)
def executable(name):
    if os.name=='nt' and name in ('apksigner','d8'):return BT/(name+'.bat')
    return BT/(name+EXT)
def compile_java(sources,dest,classpath=(),level=17,production=False):
    dest.mkdir(parents=True,exist_ok=True)
    args=['-encoding','UTF-8','-source',str(level),'-target',str(level),'-proc:none','-d',str(dest)]
    if production:args+=['-failOnWarning','-bootclasspath',str(ANDROID)]
    if classpath:args+=['-classpath',os.pathsep.join(map(str,classpath))]
    args+=list(map(str,sources))
    # Argument file avoids Windows command-line length and handles spaces/Chinese paths.
    argfile=BUILD/'compile.args'
    argfile.write_text('\n'.join('"'+x.replace('\\','/').replace('"','\\"')+'"' for x in args)+'\n',encoding='utf-8')
    run([JAVA,'-jar',ECJ,'@'+str(argfile)])
def execute(name,classpath):run([JAVA,'-cp',os.pathsep.join(map(str,classpath)),name])
def main():
    for file in (ECJ,JSON,ANDROID,executable('aapt2')):
        if not file.is_file():raise SystemExit('Missing build dependency: '+str(file))
    BUILD.mkdir(exist_ok=True);OUT.mkdir(exist_ok=True)
    for path in ('classes','generated','dex','test-classes','core-host'):
        shutil.rmtree(BUILD/path,ignore_errors=True);(BUILD/path).mkdir()
    for test in ('tests/verify_resources.py','tests/verify_serif_font.py','tests/check_boundaries.py'):
        run([sys.executable,'-X','utf8',test])
    plan=json.loads((ROOT/'tools/build-plan.json').read_text(encoding='utf-8'))
    pure=[p for layer in ('core','repository','data') for p in (ROOT/'src/com/shwan/quotaglass'/layer).glob('*.java')]
    pure += [ROOT/x for x in plan['core_sources']]
    compile_java(pure,BUILD/'core-host',[JSON],8)
    for name in plan['core_tests']:execute(name,[BUILD/'core-host',JSON])
    for name,layers in [('quota-core-repository.jar',['core','repository']),('quota-data.jar',['data'])]:
        with zipfile.ZipFile(BUILD/name,'w',zipfile.ZIP_DEFLATED) as archive:
            for layer in layers:
                for p in (BUILD/'core-host/com/shwan/quotaglass'/layer).rglob('*.class'):archive.write(p,p.relative_to(BUILD/'core-host'))
    run([executable('aapt2'),'compile','--dir','res','-o',BUILD/'resources.zip'])
    run([executable('aapt2'),'link','-o',BUILD/'base.apk','--manifest','AndroidManifest.xml','-A','assets','-I',ANDROID,'--java',BUILD/'generated',BUILD/'resources.zip'])
    libraries=list((ROOT/'libs').glob('*.jar'))
    compile_java(list((ROOT/'src').rglob('*.java'))+list((BUILD/'generated').rglob('*.java')),BUILD/'classes',[ANDROID,BT/'core-lambda-stubs.jar',*libraries],8,True)
    # SDK android.jar includes java.*; exclude those when running JDK 17+ host tests.
    api=BUILD/'host-android-api.jar'
    with zipfile.ZipFile(ANDROID) as original,zipfile.ZipFile(api,'w',zipfile.ZIP_DEFLATED) as filtered:
        for entry in original.infolist():
            if not entry.filename.startswith(('java/','javax/','org/json/')):filtered.writestr(entry,original.read(entry))
    tests=[ROOT/'tests'/(name+'.java') for name in plan['production_test_sources']]
    compile_java(tests,BUILD/'test-classes',[BUILD/'classes',JSON,api],17)
    for name in plan['production_tests']:execute(name,[BUILD/'classes',BUILD/'test-classes',JSON,api])
    classjar=BUILD/'production-classes.jar'
    with zipfile.ZipFile(classjar,'w',zipfile.ZIP_DEFLATED) as archive:
        for p in (BUILD/'classes/com').rglob('*.class'):archive.write(p,p.relative_to(BUILD/'classes'))
    run([executable('d8'),'--lib',ANDROID,'--min-api','31','--output',BUILD/'dex',classjar,*libraries])
    shutil.copyfile(BUILD/'base.apk',BUILD/'unsigned.apk')
    with zipfile.ZipFile(BUILD/'unsigned.apk','a',zipfile.ZIP_DEFLATED) as apk:
        for dex in (BUILD/'dex').glob('*.dex'):apk.write(dex,dex.name)
    run([executable('zipalign'),'-f','4',BUILD/'unsigned.apk',BUILD/'aligned.apk'])
    manifest=ET.parse(ROOT/'AndroidManifest.xml').getroot();android='{http://schemas.android.com/apk/res/android}'
    version=manifest.get(android+'versionName');code=manifest.get(android+'versionCode')
    basename='GPT-Quota-Glass-V'+version
    shutil.copyfile(BUILD/'aligned.apk',OUT/(basename+'-unsigned.apk'))
    store=ENV.get('QUOTA_SIGNING_STORE')
    if store:
        if not ENV.get('QUOTA_SIGNING_PASSWORD'):raise SystemExit('QUOTA_SIGNING_PASSWORD required')
        target=OUT/(basename+'.apk')
        run([executable('apksigner'),'sign','--ks',store,'--ks-key-alias',ENV.get('QUOTA_SIGNING_ALIAS','quota'),'--ks-pass','env:QUOTA_SIGNING_PASSWORD','--out',target,BUILD/'aligned.apk'])
        result=subprocess.check_output([str(executable('apksigner')),'verify','--verbose','--print-certs',str(target)],env=ENV,text=True,encoding='utf-8')
        expected='3d098f0dab0372eec4a5e9c63077d4ade5d38044ea7724b49c21e17a3f2c74b2'
        if expected not in result:raise SystemExit('Original signing certificate mismatch')
        print(result)
        run([executable('zipalign'),'-c','4',target])
    else:print('Unsigned build: no release signing credentials configured.')
    metadata={'version':version,'version_code':int(code),'package':manifest.get('package'),'compile_sdk':36,'min_sdk':31,'target_sdk':36}
    (BUILD/'version.json').write_text(json.dumps(metadata,indent=2)+'\n',encoding='utf-8')
    run([executable('aapt2'),'dump','badging',BUILD/'aligned.apk'])
    run([sys.executable,'-X','utf8','tools/version_docs.py','--check'])
    print('PASS canonical production build '+version+'/'+code)
if __name__=='__main__':main()
