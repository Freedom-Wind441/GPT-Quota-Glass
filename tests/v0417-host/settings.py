"""Actual alerts() method, with recording UI adapters; keyboard and rollback callback contracts."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import subprocess, shutil, sys
root=Path(__file__).resolve().parents[2]
baseline='--baseline' in sys.argv
production=(root/'build/v0417-baseline-source' if baseline else root)/'src/com/shwan/quotaglass'
work=root/'build'/('v0417-settings-before' if baseline else 'v0417-settings')
shutil.rmtree(work,ignore_errors=True)
base=work/'src';shutil.copytree(root/'build/n4-ui-src',base)
pkg=base/'com/shwan/quotaglass'
(pkg/'N4UiTest.java').unlink(missing_ok=True)
p=pkg/'MainActivity.java';s=p.read_text(encoding="utf-8");s=s[:s.index('    void alerts() {')]
actual=source_text(production/'MainActivity.java');start=actual.index('    void alerts() {')
end=actual.index('\n    android.animation.ValueAnimator themeAnimator;',start)
p.write_text(s+actual[start:end]+'\n}', encoding="utf-8")
(pkg/'ThresholdAudit.java').write_text('''package com.shwan.quotaglass;
import android.view.*;import android.widget.*;
public class ThresholdAudit {
static int checks,failures;static void check(boolean b,String s){checks++;if(!b)failures++;System.out.println((b?"PASS ":"FAIL ")+s);}
static LiquidSlider slider(View v){if(v instanceof LiquidSlider)return (LiquidSlider)v;if(v instanceof ViewGroup)for(View x:((ViewGroup)v).children){LiquidSlider s=slider(x);if(s!=null)return s;}return null;}
static boolean text(View v,String s){if(v instanceof TextView&&((TextView)v).getText().toString().equals(s))return true;if(v instanceof ViewGroup)for(View x:((ViewGroup)v).children)if(text(x,s))return true;return false;}
public static void main(String[] args){MainActivity a=new MainActivity();a.pref.edit().putBoolean("low_enabled",true).apply();a.alerts();LiquidSlider s=slider(a.page);
s.userProgress(37);check(a.pref.getInt("low_threshold",20)==37,"keyboard/accessibility value persists without touch-stop");
check(text(a.page,"提醒阈值  37%"),"keyboard value label follows input");
a.pref.edit().putInt("low_threshold",37).apply();s.tracking=true;s.listener.onStartTrackingTouch(s);s.userProgress(72);
check(a.pref.getInt("low_threshold",20)==37,"drag does not commit before release");s.setProgress(37);s.listener.onStopTrackingTouch(s);s.tracking=false;
check(s.getProgress()==37&&a.pref.getInt("low_threshold",0)==37&&text(a.page,"提醒阈值  37%"),"cancel restores value, preference and visible label together");
s.setProgress(18);check(a.pref.getInt("low_threshold",0)==37,"programmatic presentation cannot write preference");
a.pref.edit().putBoolean("low_enabled",false).apply();s.userProgress(41);check(a.pref.getInt("low_threshold",0)==37,"disabled feature rejects late value callback");
a.pref.edit().putBoolean("low_enabled",true).apply();a.currentScroll=new LinearLayout(a);s.userProgress(45);check(a.pref.getInt("low_threshold",0)==37,"detached page rejects late keyboard save");
System.out.println("RESULT "+checks+" checks, "+failures+" failures");if(args.length==0&&failures>0)throw new AssertionError();if(args.length>0&&failures<2)throw new AssertionError("baseline defects not reproduced");}}
''', encoding="utf-8")
names=['MonitorSettings','SettingsController','SettingsRoutes','SettingsPages','SettingsSurfacePage','PersonalizationPage','SettingsReveal','ColorPreferences','ColorEditSession','SystemPalette','ThemeColors','InteractionMotion','GlassTransparency','AppearancePolicy','AppearancePreferences','AppearanceState','BackupConfig']
sources=list(base.rglob('*.java'))+[root/'src/com/shwan/quotaglass'/f'{n}.java' for n in names]+[root/'src/com/shwan/quotaglass/core/RefreshPolicy.java']
classes=work/'classes';classes.mkdir()
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(classes),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(classes),'com.shwan.quotaglass.ThresholdAudit',*(['baseline'] if baseline else [])],check=True)
