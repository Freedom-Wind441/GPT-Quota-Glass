from pathlib import Path
import shutil
root=Path('build/architecture-host-src');shutil.rmtree(root,ignore_errors=True)
for directory in ['tests/ui-host/src','tests/live-host/src','tests/safety-host/src']:
 for p in Path(directory).rglob('*.java'):
  if '/android/' not in str(p):continue
  q=root/p.relative_to(directory);q.parent.mkdir(parents=True,exist_ok=True);q.write_text(p.read_text(encoding="utf-8"), encoding="utf-8")
# Real notification signatures and spies; only Android framework is replaced.
(root/'android/os/SystemClock.java').write_text(Path('tests/live-host/src/android/os/SystemClock.java').read_text(encoding="utf-8"), encoding="utf-8")
for name in ['android/app/Notification.java','android/app/NotificationManager.java','android/app/NotificationChannel.java','android/app/PendingIntent.java','android/os/Bundle.java']:
 (root/name).write_text((Path('tests/live-host/src')/name).read_text(encoding="utf-8"), encoding="utf-8")
files={
'android/content/Context.java':'''package android.content;public class Context {public final SharedPreferences prefs=new SharedPreferences();public final android.app.NotificationManager manager=new android.app.NotificationManager();public SharedPreferences getSharedPreferences(String n,int m){return prefs;}public Context getApplicationContext(){return this;}public <T>T getSystemService(Class<T> t){return t.cast(manager);}public android.content.res.Resources getResources(){return new android.content.res.Resources();}public int permission;public int checkSelfPermission(String p){return permission;}public String getPackageName(){return "com.shwan.quotaglass";}}''',
'android/content/ComponentName.java':'package android.content;public class ComponentName {public ComponentName(Context c,Class<?> k){}}',
'android/content/res/ColorStateList.java':'package android.content.res;public class ColorStateList {public static ColorStateList valueOf(int v){return new ColorStateList();}}',
'android/util/SizeF.java':'package android.util;public class SizeF {final float w,h;public SizeF(float w,float h){this.w=w;this.h=h;}public float getWidth(){return w;}public float getHeight(){return h;}}',
'android/appwidget/AppWidgetProvider.java':'package android.appwidget;public class AppWidgetProvider {public void onUpdate(android.content.Context c,AppWidgetManager m,int[] ids){}public void onAppWidgetOptionsChanged(android.content.Context c,AppWidgetManager m,int id,android.os.Bundle b){}}',
'android/appwidget/AppWidgetManager.java':'''package android.appwidget;public class AppWidgetManager {public static final String OPTION_APPWIDGET_SIZES="sizes",OPTION_APPWIDGET_MIN_WIDTH="minw",OPTION_APPWIDGET_MAX_WIDTH="maxw",OPTION_APPWIDGET_MIN_HEIGHT="minh",OPTION_APPWIDGET_MAX_HEIGHT="maxh";public static final AppWidgetManager instance=new AppWidgetManager();public android.widget.RemoteViews last;public int posts;public boolean failLookup;public static AppWidgetManager getInstance(android.content.Context c){return instance;}public int[] getAppWidgetIds(android.content.ComponentName n){if(failLookup)throw new IllegalStateException("widget host");return new int[]{1};}public android.os.Bundle getAppWidgetOptions(int id){return new android.os.Bundle();}public void updateAppWidget(int id,android.widget.RemoteViews v){last=v;posts++;}}''',
'android/widget/RemoteViews.java':'''package android.widget;import java.util.*;public class RemoteViews {public Map<Integer,String> text=new LinkedHashMap<>();public java.util.List<RemoteViews> variants=new ArrayList<>();public Map<Integer,Integer> levels=new HashMap<>();public RemoteViews(String p,int id){}public RemoteViews(Map<android.util.SizeF,RemoteViews> v){variants.addAll(v.values());}public RemoteViews(RemoteViews a,RemoteViews b){variants.add(a);variants.add(b);}public void setViewPadding(int a,int b,int c,int d,int e){}public void setColorStateList(int i,String s,android.content.res.ColorStateList l){}public void setViewVisibility(int i,int v){}public void setTextViewText(int i,CharSequence s){text.put(i,s.toString());}public void setContentDescription(int i,CharSequence s){}public void setImageViewBitmap(int i,android.graphics.Bitmap b){}public void setInt(int i,String s,int value){levels.put(i,value);}public void setOnClickPendingIntent(int i,android.app.PendingIntent p){}}''',
'com/shwan/quotaglass/UiStyle.java':'package com.shwan.quotaglass;class UiStyle {static int dp(android.content.Context c,int x){return x;}static int fontMode(android.content.Context c){return 1;}static int mode(android.content.Context c){return 0;}}',
'com/shwan/quotaglass/Actions.java':'package com.shwan.quotaglass;class Actions{}',
'com/shwan/quotaglass/LoginActivity.java':'package com.shwan.quotaglass;class LoginActivity{}',
'com/shwan/quotaglass/MainActivity.java':'''package com.shwan.quotaglass;class MainActivity extends android.content.Context {boolean querying;int toasts,renders;com.shwan.quotaglass.core.QuotaSnapshot rendered;boolean isDestroyed(){return false;}boolean isFinishing(){return false;}void toast(String s){toasts++;}void refreshQuotaPresentation(){render();}void render(){renders++;rendered=Store.snapshot(this,System.currentTimeMillis());}}'''
}
for name,s in files.items():
 p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(s, encoding="utf-8")
p=root/'android/app/Notification.java';s=p.read_text(encoding="utf-8").replace('public static final int VISIBILITY_PRIVATE=0;', 'public static final int VISIBILITY_PRIVATE=0,FLAG_PROMOTED_ONGOING=1;public int flags;public boolean hasPromotableCharacteristics(){return true;}')
s=s.replace('public Notification build(){return n;}', 'public Builder setAutoCancel(boolean b){return this;}public Builder addAction(Action a){return this;}public Notification build(){return n;}')
s=s.replace('public static class BigTextStyle', 'public static class Action {public static class Builder {public Builder(Object icon,String title,PendingIntent i){}public Action build(){return new Action();}}}public static class BigTextStyle');p.write_text(s, encoding="utf-8")
p=root/'android/app/PendingIntent.java';s=p.read_text(encoding="utf-8").replace('public static PendingIntent getActivity','public static PendingIntent getBroadcast(Context c,int id,Intent i,int flags){return getActivity(c,id,i,flags);}public static PendingIntent getActivity');p.write_text(s, encoding="utf-8")
p=root/'android/app/NotificationManager.java';s=p.read_text(encoding="utf-8").replace('IMPORTANCE_HIGH=4;','IMPORTANCE_HIGH=4,IMPORTANCE_DEFAULT=3,IMPORTANCE_LOW=2,IMPORTANCE_NONE=0;public boolean enabled=true,promotionAllowed=true,failPromotion;public boolean areNotificationsEnabled(){if(failAccess)throw new IllegalStateException("access service");return enabled;}public boolean canPostPromotedNotifications(){if(failPromotion)throw new IllegalStateException("promotion service");return promotionAllowed;}');p.write_text(s, encoding="utf-8")
p=root/'android/os/Bundle.java';s=p.read_text(encoding="utf-8").replace('public class Bundle{','public class Bundle{public String value;').replace('public void putString(String k,String v){m.put(k,v);}', 'public void putString(String k,String v){m.put(k,v);value=v;}').replace('public class Bundle{','public class Bundle{public int getInt(String k,int d){return d;}public <T>java.util.ArrayList<T> getParcelableArrayList(String k){return null;}public <T>java.util.ArrayList<T> getParcelableArrayList(String k,Class<T> t){return null;}');p.write_text(s, encoding="utf-8")
p=root/'android/util/Log.java';s=p.read_text(encoding="utf-8").replace('public class Log {','public class Log {public static int e(String a,String b,Throwable t){return 0;}');p.write_text(s, encoding="utf-8")
p=root/'android/view/View.java';s=p.read_text(encoding="utf-8").replace('public class View {','public class View {public static final int VISIBLE=0,GONE=8;');p.write_text(s, encoding="utf-8")
p=root/'android/graphics/drawable/Icon.java';s=p.read_text(encoding="utf-8").replace('public class Icon{','public class Icon{public static Icon createWithResource(android.content.Context c,int id){return new Icon();}');p.write_text(s, encoding="utf-8")

p=root/'android/content/res/Configuration.java';s=p.read_text(encoding="utf-8").replace('public class Configuration {','public class Configuration {public float fontScale=1;').replace('public class Configuration{','public class Configuration{public float fontScale=1;');p.write_text(s, encoding="utf-8")

p=root/'android/content/SharedPreferences.java';s=p.read_text(encoding="utf-8").replace('public class SharedPreferences {','public class SharedPreferences {public boolean failCommit;').replace('return true;}public void apply()', 'return !failCommit;}public void apply()');p.write_text(s, encoding="utf-8")

p=root/'com/shwan/quotaglass/SystemPalette.java';p.write_text(Path('tests/ui-host/src/com/shwan/quotaglass/SystemPalette.java').read_text(encoding="utf-8"), encoding="utf-8")

q=root/"com/shwan/quotaglass/MonitorRuntime.java"
q.parent.mkdir(parents=True,exist_ok=True)
q.write_text('package com.shwan.quotaglass;\nfinal class MonitorRuntime {\n static final String STATE="monitor_state";\n static com.shwan.quotaglass.core.ConsumptionMonitor.State load(android.content.Context c){return new com.shwan.quotaglass.core.ConsumptionMonitor.State();}static boolean enabled(android.content.Context c){return false;}\n static boolean configured(android.content.Context c){return false;}\n static final String PERIODIC="periodic_broadcast",PERIODIC_INTERVAL="periodic_interval";static void periodicChanged(android.content.Context c){}static boolean managed(android.content.Context c){return false;}\n static long now(){return System.currentTimeMillis();}\n static long blockedUntil(android.content.Context c){return 0;}static boolean beginQuery(android.content.Context c,boolean manual){return true;}static String manualWaitMessage(android.content.Context c){return "wait";}\n static String status(android.content.Context c){return "";}\n static void completed(android.content.Context c,com.shwan.quotaglass.repository.QuotaRepository.Receipt r){}\n static void reset(android.content.Context c){}\n}\n', encoding="utf-8")

(root/"com/shwan/quotaglass/ConsumptionAlerts.java").write_text("package com.shwan.quotaglass;final class ConsumptionAlerts {static long postedGeneration=-1, postedVersion=-1;}\n", encoding="utf-8")

(root/"com/shwan/quotaglass/MonitorDiagnostics.java").write_text('package com.shwan.quotaglass;\n/** Monitoring diagnostic boundary for tests outside the N4 suite. */\nfinal class MonitorDiagnostics {\n static final String KEY="monitor_diagnostics";\n enum Event {QUERY_STARTED,QUERY_SUCCESS,QUERY_FAILURE,NOTIFICATION_ACCEPTED,NOTIFICATION_FAILED,NOTIFICATION_BLOCKED,HTTP_ATTEMPT}enum Endpoint{WHAM,CODEX}enum Phase{CONNECT,RESPONSE,BODY,COMPLETE}static void http(android.content.Context c,long epoch,Endpoint endpoint,Phase phase,int status,long started,com.shwan.quotaglass.core.QuotaSnapshot.Error error){}\n static void record(android.content.Context c,Event e){}\n static void record(android.content.Context c,Event e,com.shwan.quotaglass.core.QuotaSnapshot.Error error){}\n static String report(android.content.Context c){return "";}\n}\n', encoding="utf-8")

# Failure at notification preparation is separate from notify() rejection.
p=root/'android/app/Notification.java'
s=p.read_text(encoding="utf-8").replace('public static final int VISIBILITY_PRIVATE', 'public static boolean failBuilder;public static final int VISIBILITY_PRIVATE').replace('public Builder(Context c,String channel){}', 'public Builder(Context c,String channel){if(failBuilder&&channel.equals("consumption_quota"))throw new IllegalStateException("builder fixture");}')
p.write_text(s, encoding="utf-8")

import runpy
runpy.run_path("tests/v0418-host/support.py")["platform"](root)

p=root/'android/app/Notification.java'
s=p.read_text(encoding="utf-8").replace('public long timeout;', 'public long timeout, when;public boolean chrono,countDown;')
s=s.replace('public Builder setTimeoutAfter', 'public Builder setWhen(long at){n.when=at;return this;}public Builder setUsesChronometer(boolean b){n.chrono=b;return this;}public Builder setChronometerCountDown(boolean b){n.countDown=b;return this;}public Builder setTimeoutAfter')
p.write_text(s, encoding="utf-8")

# V0.44.1: framework copies extras additively; delayed tasks must not run during immediate drain.
p=root/'android/app/Notification.java';s=p.read_text(encoding="utf-8").replace('n.extras=b;', 'n.extras.putAll(b);');p.write_text(s, encoding="utf-8")
p=root/'android/os/Bundle.java';s=p.read_text(encoding="utf-8").replace('public class Bundle{','public class Bundle{public void putAll(Bundle b){m.putAll(b.m);}') ;p.write_text(s, encoding="utf-8")
p=root/'android/os/Handler.java';s=p.read_text(encoding="utf-8").replace('public class Handler {','public class Handler {public static final java.util.Queue<Runnable> delayed=new java.util.concurrent.ConcurrentLinkedQueue<>();public boolean postDelayed(Runnable r,long ms){delayed.add(r);return true;}public void removeCallbacks(Runnable r){delayed.remove(r);pending.remove(r);}') ;p.write_text(s, encoding="utf-8")

# Privileged boundary is replaced only for unrelated host regressions. Real backend has its own suite.
(root/'com/shwan/quotaglass/HyperOsShizuku.java').write_text('package com.shwan.quotaglass;final class HyperOsShizuku {static void awaitPending(){}static boolean authorized(){return false;}static void init(android.content.Context c){}static void request(android.content.Context c){}static String status(android.content.Context c){return "Shizuku unavailable in ordinary host fixture";}static boolean submit(android.content.Context c,int id,android.app.Notification n,QuotaRevision r){return false;}}', encoding="utf-8")
