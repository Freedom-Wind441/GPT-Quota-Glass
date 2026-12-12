from pathlib import Path
import shutil, subprocess
root=Path(__file__).resolve().parents[2]
base=root/'build/n4-ui-src';shutil.rmtree(base,ignore_errors=True)
shutil.copytree(root/'build/personalization-host-src',base)
pkg=base/'com/shwan/quotaglass'
for name in ['MonitorSettings.java','PersonalizationTest.java']:(pkg/name).unlink(missing_ok=True)
p=base/'android/view/Gravity.java';s=p.read_text(encoding="utf-8").replace('public class Gravity {','public class Gravity {public static final int CENTER=17;');p.write_text(s, encoding="utf-8")
p=pkg/'UiStyle.java';s=p.read_text(encoding="utf-8").replace('static android.app.AlertDialog show(android.app.AlertDialog.Builder b){', 'static android.app.AlertDialog.Builder last;static android.app.AlertDialog show(android.app.AlertDialog.Builder b){last=b;');p.write_text(s, encoding="utf-8")
p=pkg/'MainActivity.java';s=p.read_text(encoding="utf-8").replace('button(b,s,()->change.accept(null,!value));','final boolean[] checked={value};button(b,s,()->{checked[0]=!checked[0];change.accept(null,checked[0]);});').replace('void publish(){', '''int plans;void planSaved(){plans++;}void render(){renders++;}
LinearLayout block(){LinearLayout b=new LinearLayout(this);page.addView(b);return b;}
void row(LinearLayout b,String title,String value,Runnable action){row(b,title,value,action,"");}
void publish(){''');p.write_text(s, encoding="utf-8")
(pkg/'MonitorRuntime.java').write_text('''package com.shwan.quotaglass;class MonitorRuntime {
static final String ENABLED="adaptive_enabled",ALERTS="consumption_alerts",INTERVAL="adaptive_interval",THRESHOLD="consumption_threshold",MODE="consumption_mode",TIME="consumption_interval",PERIODIC="periodic_broadcast",PERIODIC_INTERVAL="periodic_interval";static void periodicChanged(MainActivity c){}
static int activeInterval(MainActivity c){return Math.min(c.prefs().getInt("interval",15),c.prefs().getInt(INTERVAL,5));}static int resets;static boolean configured(MainActivity c){return c.prefs().getBoolean(ENABLED,false);}
static void resetBaselines(MainActivity c){resets++;}static String status(android.content.Context c){return "等待有效数据";}static String homeStatus(android.content.Context c){return ((MainActivity)c).prefs().getBoolean(ENABLED,false)?"等待有效数据":"";}}
''', encoding="utf-8")
(pkg/'ScheduleReceiver.java').write_text('''package com.shwan.quotaglass;class ScheduleReceiver {
static int interval(MainActivity c){return c.prefs().getInt("interval",15);}static final int[] MINUTES={5,10,15,30,60,180,300};static final String[] LABELS={"每5分钟","每10分钟","每15分钟","每30分钟","每1小时","每3小时","每5小时"};}
''', encoding="utf-8")
# (pkg/'N4UiTest.java').write_text -- adapter boundary retained for current suite
if __name__ == '__main__':
    import sys
    subprocess.run([sys.executable, str(root/'tests/v0416-host/ui.py')], check=True)
