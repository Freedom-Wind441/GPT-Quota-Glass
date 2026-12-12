import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import subprocess,shutil,sys
root=Path(__file__).resolve().parents[2]
cp=':'.join(map(str,[root/'build/architecture-host',root.parent/'toolchain/json.jar']))
ecj=['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none']
out=root/'build/v0418-device';out.mkdir(parents=True,exist_ok=True)
sources=[root/'src/com/shwan/quotaglass'/f'{n}.java' for n in ['FeatureModule','FeatureRegistry','AppFeatures']]+[root/'tests/v0418-host/DeviceContract.java']
subprocess.run(ecj+['-classpath',cp,'-d',str(out),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(out)+':'+cp,'com.shwan.quotaglass.DeviceContract'],check=True)
for future in [False]:
    work=root/'build'/('v0418-ui-future' if future else 'v0418-ui');shutil.rmtree(work,ignore_errors=True)
    base=work/'src';shutil.copytree(root/'build/n4-ui-src',base)
    pkg=base/'com/shwan/quotaglass';(pkg/'N4UiTest.java').unlink(missing_ok=True)
    # Refresh every new production type; copied framework adapters are explicit fixtures only.
    for name in ['DeviceProfile','SystemSurfaceAdapter','SystemSurfaces','FeatureModule','FeatureUi','FeatureRegistry','AppFeatures','FeaturePage']:
        (pkg/f'{name}.java').write_text((root/'src/com/shwan/quotaglass'/f'{name}.java').read_text(encoding="utf-8"), encoding="utf-8")
    p=pkg/'MainActivity.java';s=p.read_text(encoding="utf-8");actual=source_text(root/'src/com/shwan/quotaglass/MainActivity.java')
    def method(signature):
        start=actual.index(signature);end=actual.index('{',start)+1;depth=1
        while depth:depth+=(actual[end]=='{')-(actual[end]=='}');end+=1
        return actual[start:end]
    s=s.replace('void openSection(int n){section=n;}',method('void openSection(int target)'))
    s=s.rsplit('}',1)[0]+'int transition;'+method('String wizardSurfaceTitle()')+'}'
    p.write_text(s, encoding="utf-8")
    if future:
        p=pkg/'SystemSurfaces.java';s=p.read_text(encoding="utf-8").replace('Collections.singletonList(new ColorOs())','Arrays.asList(new ColorOs(), new FutureSurface())');p.write_text(s, encoding="utf-8")
        test=(root/'tests/v0418-host/DeviceContract.java').read_text(encoding="utf-8");inner=test[test.index('    static class FutureSurface'):test.rfind('\n}')]
        (pkg/'FutureSurface.java').write_text('package com.shwan.quotaglass;'+inner.replace('static class FutureSurface','class FutureSurface'), encoding="utf-8")
    classes=work/'classes';classes.mkdir()
    names=['MonitorSettings','SettingsController','SettingsRoutes','SettingsPages','SettingsSurfacePage','PersonalizationPage','SettingsReveal','ColorPreferences','ColorEditSession','SystemPalette','ThemeColors','InteractionMotion','GlassTransparency','AppearancePolicy','AppearancePreferences','AppearanceState','BackupConfig']
    sources=list(base.rglob('*.java'))+[root/'src/com/shwan/quotaglass'/f'{n}.java' for n in names]
    sources += [root/'src/com/shwan/quotaglass/core/RefreshPolicy.java',root/'examples/RemainingFeature.java',root/'tests/v0418-host/FeatureUiTest.java']
    subprocess.run(ecj+['-d',str(classes),*map(str,sources)],check=True)
    subprocess.run(['java','-cp',str(classes),'com.shwan.quotaglass.FeatureUiTest',*(['future']if future else[])],check=True)
