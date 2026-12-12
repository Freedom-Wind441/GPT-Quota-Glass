"""Actual settings constructors and extracted low-alert controls; explicit recording View adapters."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import subprocess, shutil
root=Path(__file__).resolve().parents[2]
# Reuse adapters from the existing UI suite, without its superseded assertions.
scope={'__file__':str(root/'tests/n4-host/ui.py')}
exec((root/'tests/n4-host/ui.py').read_text(encoding="utf-8").split("(pkg/'N4UiTest.java').write_text")[0],scope)
base=scope['base'];pkg=scope['pkg']
p=pkg/'MainActivity.java';s=p.read_text(encoding="utf-8").replace('void polling(){}','void polling(){MonitorSettings.updates(this);}')
s=s.replace('void alerts(){row(page,"低额度提醒","",()->{},"");}','')
s=s.replace('void group(String s,String help){}','void group(String s,String help){page.addView(text(s,18,0));}')
source=source_text(root/'src/com/shwan/quotaglass/MainActivity.java')
interval=source[source.index('    void chooseInterval(LinearLayout b, Runnable refresh)'):
                source.index('    void polling()')]
s=s.replace('Object rowBackground','MainActivity uiContext(){return this;}'+interval+'Object rowBackground')
(pkg/'SettingsSelector.java').write_text('''package com.shwan.quotaglass;
import java.util.function.IntConsumer;
final class SettingsSelector {
    static SettingsSelector last;
    final String title;
    final String[] labels;
    final int selected;
    final IntConsumer callback;
    SettingsSelector(String title, String[] labels, int selected, IntConsumer callback) {
        this.title=title;this.labels=labels;this.selected=selected;this.callback=callback;
    }
    static void show(MainActivity a,String title,String[] labels,int selected,IntConsumer callback){
        last=new SettingsSelector(title,labels,selected,callback);
    }
    void choose(int index){callback.accept(index);}
}
''', encoding="utf-8")
start=source.index('    void alerts() {');end=source.index('\n    android.animation.ValueAnimator themeAnimator;',start)
s=s.rsplit('}',1)[0]+source[start:end]+'\n}'
p.write_text(s, encoding="utf-8")
p=pkg/'MonitorRuntime.java';s=p.read_text(encoding="utf-8").replace('configured(MainActivity c){return c.prefs()','configured(android.content.Context c){return Store.p(c)');p.write_text(s, encoding="utf-8")
(pkg/'Vault.java').write_text('package com.shwan.quotaglass;class Vault {static boolean connected(android.content.Context c){return true;}}', encoding="utf-8")
(pkg/'N4UiTest.java').write_text(r'''package com.shwan.quotaglass;
import android.view.*;import android.widget.*;
public class N4UiTest {
static int checks;static void check(boolean v,String s){checks++;if(!v)throw new AssertionError(s);}
static View find(View v,String text){if(v.getVisibility()==View.GONE)return null;if(v instanceof TextView&&text.equals(((TextView)v).getText().toString()))return v;if(v instanceof ViewGroup)for(View child:((ViewGroup)v).children){View x=find(child,text);if(x!=null)return x;}return null;}
static void click(View v,String text){View x=find(v,text);check(x!=null,"present: "+text);while(x.click==null&&x.parent!=null)x=x.parent;x.performClick();InteractionMotion.finishTree(v);}
static void page(MainActivity a){a.page=new LinearLayout(a);a.currentScroll=a.page;SettingsPages.notifications(a);}
public static void main(String[] args){
MainActivity a=new MainActivity();SettingsPages.home(a);check(find(a.page,"更新与通知")!=null&&find(a.page,"自动查询")==null&&find(a.page,"通知")==null,"one merged home entry");click(a.page,"更新与通知");check(a.section==8,"canonical destination");check(SettingsRoutes.title(8).equals("更新与通知")&&SettingsRoutes.title(13).equals(SettingsRoutes.title(8)),"legacy and canonical titles match");
page(a);check(find(a.page,"额度更新")!=null&&find(a.page,"通知提醒")!=null,"two named groups");check(find(a.page,"查询间隔")==null&&find(a.page,"自适应额度监测")==null,"automatic-off hides child strategy");check(find(a.page,"提醒阈值  20%")==null&&find(a.page,"下降幅度")==null&&find(a.page,"播报间隔")==null,"feature-off hides parameters");
Object owner=a.page;int renders=a.renders;click(a.page,"自动查询");check(a.page==owner&&a.renders==renders,"automatic toggle preserves page owner");check(find(a.page,"查询间隔")!=null&&find(a.page,"自适应额度监测")!=null&&find(a.page,"使用中检测间隔")==null,"adaptive is automatic child, interval waits for adaptive");
click(a.page,"自适应额度监测");check(find(a.page,"使用中检测间隔")!=null&&a.pref.getBoolean(MonitorRuntime.ENABLED,false),"adaptive enables child controls");
click(a.page,"使用中检测间隔");SettingsSelector stale=SettingsSelector.last;click(a.page,"自适应额度监测");stale.choose(1);check(!a.pref.contains(MonitorRuntime.INTERVAL),"late disabled strategy picker cannot save");
click(a.page,"自适应额度监测");click(a.page,"使用中检测间隔");SettingsSelector.last.choose(1);check(a.pref.getInt(MonitorRuntime.INTERVAL,0)==10,"active interval saves chosen value");
click(a.page,"定期额度播报");click(a.page,"播报间隔");check(SettingsSelector.last.labels.length==7&&SettingsSelector.last.selected==4,"periodic picker options and initial index");SettingsSelector.last.choose(4);check(a.pref.getInt(MonitorRuntime.PERIODIC_INTERVAL,0)==60&&a.pref.getInt("interval",15)==15,"broadcast interval does not change query interval");
click(a.page,"消耗播报");check(find(a.page,"下降幅度")!=null,"consumption opens own parameters");
click(a.page,"下降幅度");check(SettingsSelector.last.labels.length==6&&SettingsSelector.last.selected==2,"threshold picker options and initial index");SettingsSelector.last.choose(3);
check(a.pref.getInt(MonitorRuntime.THRESHOLD,0)==10,"threshold saves chosen value");
click(a.page,"播报方式");check(SettingsSelector.last.labels.length==3&&SettingsSelector.last.selected==0,"mode picker options and initial index");SettingsSelector.last.choose(2);
check(a.pref.getInt(MonitorRuntime.MODE,0)==2&&find(a.page,"提醒间隔")!=null,"combined mode enables time and threshold");
click(a.page,"播报方式");SettingsSelector.last.choose(0);click(a.page,"自动查询");check(find(a.page,"查询间隔")==null&&find(a.page,"使用中检测间隔")==null,"automatic-off collapses all child strategies");check(a.pref.getBoolean(MonitorRuntime.ENABLED,false)&&a.pref.getInt(MonitorRuntime.INTERVAL,0)==10&&a.pref.getBoolean(MonitorRuntime.ALERTS,false)&&a.pref.getBoolean(MonitorRuntime.PERIODIC,false),"automatic-off preserves independent configuration");check(find(a.page,"自动查询已关闭")!=null,"dependent alerts state actual pause");
click(a.page,"自动查询");check(find(a.page,"使用中检测间隔")!=null&&find(a.page,"自动查询已关闭")==null,"resume restores children and clears pause text in place");
click(a.page,"查询间隔");SettingsSelector.last.choose(0);check(a.pref.getInt("interval",0)==5&&a.pref.getInt(MonitorRuntime.PERIODIC_INTERVAL,0)==60&&a.pref.getInt(MonitorRuntime.INTERVAL,0)==10,"shorter query interval retains saved adaptive choice and separate broadcast interval");
click(a.page,"使用中检测间隔");check(SettingsSelector.last.labels.length==1&&SettingsSelector.last.selected==0,"effective adaptive options limited by query interval");
click(a.page,"低额度提醒");check(find(a.page,"提醒阈值  20%")!=null,"low alert threshold expands");click(a.page,"低额度提醒");check(find(a.page,"提醒阈值  20%")==null,"low alert threshold collapses");
click(a.page,"播报间隔");stale=SettingsSelector.last;click(a.page,"定期额度播报");stale.choose(0);check(a.pref.getInt(MonitorRuntime.PERIODIC_INTERVAL,0)==60,"late disabled periodic picker cannot save");
click(a.page,"播报方式");stale=SettingsSelector.last;click(a.page,"消耗播报");stale.choose(1);check(a.pref.getInt(MonitorRuntime.MODE,0)==0,"late disabled consumption picker cannot save");
for(int n=0;n<20;n++){click(a.page,"自动查询");check(a.page==owner&&a.renders==renders,"rapid toggles preserve owner and avoid render");}
click(a.page,"自适应额度监测");check(find(a.page,"使用中检测间隔")==null,"adaptive remains an independently remembered strategy");
System.out.println("PASS merged settings "+checks+" checks; actual constructors / low-alert excerpt, recording View adapters");}}
''', encoding="utf-8")
sources=list(base.rglob('*.java'))+[root/'src/com/shwan/quotaglass'/f'{n}.java' for n in ['MonitorSettings','SettingsController','SettingsRoutes','SettingsPages','SettingsSurfacePage','PersonalizationPage','SettingsReveal','ColorPreferences','ColorEditSession','SystemPalette','ThemeColors','InteractionMotion','GlassTransparency','AppearancePolicy','AppearancePreferences','AppearanceState','BackupConfig']]+[root/'src/com/shwan/quotaglass/core/RefreshPolicy.java']
out=root/'build/v0416-ui';out.mkdir(exist_ok=True)
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(out),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(out),'com.shwan.quotaglass.N4UiTest'],check=True)
