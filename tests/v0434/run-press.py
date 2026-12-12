"""Current adapters for the older production press/geometry driver; no native render claim."""
from pathlib import Path
import subprocess
root=Path(__file__).resolve().parents[2]
scope={'__file__':str(root/'tests/verify_v0395.py')}
source=(root/'tests/verify_v0395.py').read_text(encoding="utf-8")
exec(source.split('\nfor name,text in files.items():',1)[0],scope)
files=scope['files'];stubs=scope['stubs'];out=scope['out'];src=scope['src']
# New tabs and clock hooks were added after the old fixture, independent of this patch.
files['com/shwan/quotaglass/NavigationTabs.java']=(src/'NavigationTabs.java').read_text(encoding="utf-8")
for name in ['QuotaRecordsPage','QuotaAnalysisPage']:
 files['com/shwan/quotaglass/'+name+'.java']='package com.shwan.quotaglass;class '+name+'{static void refreshClock(android.view.View v){}}'
files['com/shwan/quotaglass/MainActivity.java']=files['com/shwan/quotaglass/MainActivity.java'].replace('public class MainActivity extends Context {','public class MainActivity extends Context {boolean refreshAnalysis(android.view.View v){return false;}')
files['com/shwan/quotaglass/SettingsRefreshProbe.java']=files['com/shwan/quotaglass/SettingsRefreshProbe.java'].replace('a.tab=2;', 'a.tab=NavigationTabs.SETTINGS;')
for name,text in files.items():
 p=stubs/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text, encoding="utf-8")
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(out/'classes'),*[str(p) for p in stubs.rglob('*.java')],*[str(src/(n+'.java')) for n in ['GlassTouch','PressMotion','PressBackground','QuotaRing','RingPolicy','ActivityUsageFormat']]],check=True)
for name in ['V0395Test','SettingsRefreshProbe']:
 subprocess.run(['java','-cp',str(out/'classes'),'com.shwan.quotaglass.'+name],check=True)
