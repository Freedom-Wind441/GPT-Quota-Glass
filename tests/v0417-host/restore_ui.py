"""Real UiStrings and verbatim Backup completion/consume methods, with lifecycle/locale spies."""
from pathlib import Path
import subprocess,sys,shutil
root=Path(__file__).resolve().parents[2];baseline='--baseline' in sys.argv
sourceRoot=root/'build/v0417-baseline-source' if baseline else root
production=sourceRoot/'src/com/shwan/quotaglass'
work=root/'build'/('v0417-restore-before' if baseline else 'v0417-restore');shutil.rmtree(work,ignore_errors=True)
base=work/'src';base.mkdir(parents=True)
files={}
for name in ['android/os/Build.java','android/os/LocaleList.java','android/app/LocaleManager.java','android/content/Context.java','android/content/res/Configuration.java','android/content/res/Resources.java','com/shwan/quotaglass/Store.java']:
    files[name]=(root/'build/text-host-src'/name).read_text(encoding="utf-8")
files['android/content/res/AssetManager.java']='package android.content.res;public class AssetManager {public java.io.InputStream open(String name)throws java.io.IOException{return new java.io.FileInputStream(System.getProperty("audit.assets")+"/"+name);}}'
files['android/os/LocaleList.java']=files['android/os/LocaleList.java'].replace('public boolean isEmpty()', 'public boolean equals(Object o){return o instanceof LocaleList&&java.util.Arrays.equals(locales,((LocaleList)o).locales);}public int hashCode(){return java.util.Arrays.hashCode(locales);}public boolean isEmpty()')
files['android/content/Context.java']=files['android/content/Context.java'].replace('public final android.app.LocaleManager locale=', 'public static final android.app.LocaleManager locale=')
files['android/app/Activity.java']='package android.app;public class Activity extends android.content.Context {public int recreates;public void recreate(){recreates++;}}'
files['com/shwan/quotaglass/MainActivity.java']='''package com.shwan.quotaglass;class MainActivity extends android.app.Activity {boolean presentationActive=true,destroyed;int infos,renders;boolean isDestroyed(){return destroyed;}boolean isFinishing(){return false;}android.content.Context getApplicationContext(){return this;}void info(String t,String s){infos++;}void render(){renders++;}}'''
files['com/shwan/quotaglass/Surfaces.java']='package com.shwan.quotaglass;class Surfaces {static boolean english;static void refresh(android.content.Context c){english=UiStrings.english(c);}}'
backup=(production/'Backup.java').read_text(encoding="utf-8")
fields=backup[backup.index('    static volatile boolean running;'):backup.index('    Backup(MainActivity a)')]
start=backup.index('                                        running = false;')
end=backup.index('                                    });',start)
files['com/shwan/quotaglass/Backup.java']='package com.shwan.quotaglass;class Backup {\n'+fields+'\nstatic void complete(MainActivity a,boolean didRestore,boolean includesLanguage,String text){\n'+backup[start:end]+'\n}}'
files['com/shwan/quotaglass/RestoreAudit.java']='''package com.shwan.quotaglass;import java.util.*;import android.os.*;
public class RestoreAudit {static int checks,failures;static void check(boolean b,String s){checks++;if(!b)failures++;System.out.println((b?"PASS ":"FAIL ")+s);}static void locale(MainActivity a,String s){a.locale.setApplicationLocales(new LocaleList(Locale.forLanguageTag(s)));}static String language(MainActivity a){return a.locale.getApplicationLocales().get(0).getLanguage();}
public static void main(String[] args){MainActivity a=new MainActivity();Build.VERSION.SDK_INT=36;locale(a,"en");Store.pref.language=0;Backup.consume(a);Backup.complete(a,true,true,"restored");check(language(a).equals("zh"),"restored language synchronizes Android app locale");check(a.infos==0&&Backup.pendingResult!=null,"success result survives recreation instead of showing on retiring Activity");Backup.consume(new MainActivity());check(Backup.pendingResult==null,"new foreground Activity consumes result once");
MainActivity old=new MainActivity();Backup.consume(old);old.destroyed=true;MainActivity current=new MainActivity();Backup.consume(current);locale(current,"en");Store.pref.language=0;Backup.complete(old,true,true,"restored after rotation");check(language(current).equals("zh"),"in-flight restore targets replacement foreground Activity");Backup.consume(current);
locale(current,"en");Store.pref.language=1;int count=current.recreates;Backup.complete(current,true,true,"same language");check(current.recreates==count+1,"same-locale restore still rebinds appearance and fonts");Backup.consume(current);
Store.pref.language=0;count=current.recreates;Backup.complete(current,true,false,"partial config");check(language(current).equals("en")&&current.recreates==count+1,"backup without language preserves system locale and refreshes UI");Backup.consume(current);
Build.VERSION.SDK_INT=31;count=current.recreates;Backup.complete(current,true,true,"legacy API");check(current.recreates==count+1,"API31 restore recreates localized context");Backup.consume(current);
Build.VERSION.SDK_INT=36;locale(current,"en");UiStrings.language(current,0);check(!Surfaces.english,"language change refreshes surfaces after locale application");
locale(current,"en");check(UiStrings.t(current,"额度页读取").equals("Visible quota page"),"visible-page source has a complete English translation");
System.out.println("RESULT "+checks+" checks, "+failures+" failures");if(args.length==0&&failures>0)throw new AssertionError();if(args.length>0&&failures<4)throw new AssertionError("baseline defects not reproduced");}}
'''
for name,value in files.items():
    p=base/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(value, encoding="utf-8")
classes=work/'classes';classes.mkdir();cp=str(root.parent/'toolchain/json.jar')
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-classpath',cp,'-d',str(classes),*map(str,base.rglob('*.java')),str(production/'UiStrings.java')],check=True)
subprocess.run(['java','-Daudit.assets='+str(sourceRoot/'assets'),'-cp',str(classes)+':'+cp,'com.shwan.quotaglass.RestoreAudit',*(['baseline'] if baseline else [])],check=True)
