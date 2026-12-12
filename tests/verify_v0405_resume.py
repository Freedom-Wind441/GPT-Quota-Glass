"""Actual onResume control flow with production window policy and observable UI substitutes."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import subprocess
root=Path(__file__).resolve().parents[1];base=root/'build/v0405-resume-src';out=root/'build/v0405-resume'
source=source_text(root/'src/com/shwan/quotaglass/MainActivity.java')
def method(signature):
    start=source.index(signature);i=source.index('{',start);end=i+1;depth=1
    while depth:
        depth+=(source[end]=='{')-(source[end]=='}');end+=1
    return source[start:end]
files={str(p.relative_to(root/'tests/appearance-host/src')):p.read_text(encoding="utf-8") for p in (root/'tests/appearance-host/src').rglob('*.java')}
files['com/shwan/quotaglass/ResumeProbe.java']='''package com.shwan.quotaglass;import android.content.*;
class ResumeBase extends Context{protected void onResume(){}}
class ResumeProbe extends ResumeBase implements AppearanceState.Owner{
SharedPreferences prefs=new SharedPreferences();AppearanceState appearance;boolean presentationActive,wizard,dark;int tab,section=-1,renders,refreshes,themes,summaries;Object currentScroll=new Object(),navigationDock=new Object();String renderedAppearanceKey,settingsAppearanceKey,recordsAppearanceKey;
Handler h=new Handler();Runnable tick=()->{};ColorSession colorSession;
ResumeProbe(){AppearancePreferences.initialize(prefs);appearance=new AppearanceState(prefs,()->{});renderedAppearanceKey=settingsAppearanceKey=recordsAppearanceKey=settingsAppearance();}
public AppearanceState appearanceState(){return appearance;}String settingsAppearance(){return appearance.config.material+":"+appearance.config.automatic+":"+prefs.getInt("theme_mode",0)+":"+prefs.getInt("theme_seed",0);}
void refreshQuotaPresentation(){refreshes++;}void refreshTheme(boolean animate){themes++;}void refreshMaterialSummary(){summaries++;}void refreshSettingsStates(Object scroll){}boolean refreshRecords(Object scroll){return true;}void refreshQueryButtons(){}long displayedVersion;void render(){renders++;renderedAppearanceKey=settingsAppearance();}void applyThemePalette(ThemeColors p){}
static class Handler{void removeCallbacks(Runnable r){}void postDelayed(Runnable r,int time){}}static class ColorSession{int selected;}
'''+method('protected void onResume()')+'''
}
class UiQueryTask{static void attach(ResumeProbe p){}}
class Backup{static void consume(ResumeProbe p){}}
class ScheduleReceiver{static void resume(ResumeProbe p){}}
class Store{static void frame(ResumeProbe p,Runnable r){r.run();}}
class QueryState{static long version(ResumeProbe p){return 1;}}
class Surfaces{static void refresh(ResumeProbe p){}}
class ThemeColors{ThemeColors(int seed,boolean dark){}}
'''
files['com/shwan/quotaglass/ResumeTest.java']='''package com.shwan.quotaglass;
public class ResumeTest{static int checks;static void check(boolean v,String why){checks++;if(!v)throw new AssertionError(why);}public static void main(String[] args){
for(int tab=0;tab<3;tab++)for(int section:new int[]{-1,0,1}){
 ResumeProbe p=new ResumeProbe();p.tab=tab;p.section=section;Object scroll=p.currentScroll,dock=p.navigationDock;
 p.onResume();check(p.renders==0&&p.refreshes==1&&p.themes==0,"unchanged foreground uses existing content and no needless palette");check(p.currentScroll==scroll&&p.navigationDock==dock,"identity retained by actual branch");
 p.appearance.failed(p.appearance.epoch,true);p.onResume();check(p.renders==0&&p.themes==1&&p.summaries==1&&p.appearance.config.path==2,"bounded failure recovery updates palette without root rebuild");
 p.prefs.edit().putBoolean("material_auto",false).putInt("material",1).apply();p.onResume();check(p.renders==1&&p.appearance.config.material==1,"restored/changed preference re-observed before deciding reuse");
 p.onResume();check(p.renders==1,"repeat resume after change does not rebuild again");
}
 ResumeProbe p=new ResumeProbe();p.prefs.edit().putInt("theme_mode",2).apply();p.onResume();check(p.renders==1,"real theme choice uses existing rebuild path");
 p=new ResumeProbe();p.wizard=true;p.onResume();check(p.renders==1,"wizard retains existing lifecycle flow");
 System.out.println("PASS actual foreground branch "+checks+" assertions; policy real, UI collaborators substituted, not Activity/device execution");}}
'''
for name,content in files.items():
    p=base/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(content, encoding="utf-8")
out.mkdir(parents=True,exist_ok=True)
sources=list(base.rglob('*.java'))+[root/'tests/safety-host/src/android/content/SharedPreferences.java']+[root/'src/com/shwan/quotaglass'/f'{n}.java' for n in ['AppearanceState','AppearancePreferences','AppearancePolicy']]
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(out),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(out),'com.shwan.quotaglass.ResumeTest'],check=True)
