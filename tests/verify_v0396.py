#!/usr/bin/env python3
"""Execute actual Android scheduler/JobService sources against recording platform substitutes."""
from pathlib import Path
import subprocess
root = Path(__file__).resolve().parents[1]
base = root / "build/scheduling-host-src"
out = root / "build/scheduling-host"
files = {
"com/shwan/quotaglass/HyperOsShizuku.java":"package com.shwan.quotaglass;class HyperOsShizuku {static void awaitPending(){}}",
"android/os/PersistableBundle.java":'package android.os;public class PersistableBundle {java.util.Map<String,Long> data=new java.util.HashMap<>();public void putLong(String k,long v){data.put(k,v);}public long getLong(String k,long d){return data.getOrDefault(k,d);}}',
"com/shwan/quotaglass/Vault.java":'package com.shwan.quotaglass;class Vault {static boolean ready=true;static boolean connected(android.content.Context c){return ready;}}',
"com/shwan/quotaglass/MonitorRuntime.java":'package com.shwan.quotaglass;class MonitorRuntime {static boolean enabled(android.content.Context c){return false;}static boolean managed(android.content.Context c){return false;}static long blocked,report;static int span;static boolean due;static int scheduled;static long blockedUntil(android.content.Context c){return blocked;}static int effectiveInterval(android.content.Context c){return span>0?span:ScheduleReceiver.interval(c);}static boolean scheduledQueryNeeded(android.content.Context c,long expected){return true;}static void clockChanged(android.content.Context c){}static long nextDeadline(android.content.Context c,long at){return Math.max(report>0?Math.min(at,report):at,blocked);}static boolean reportQueryDue(android.content.Context c){return due;}static void reportQueryScheduled(android.content.Context c){scheduled++;due=false;}}',
"android/content/Context.java": r'''package android.content;
public class Context {
 public Context getApplicationContext(){return this;}
 public <T> T getSystemService(Class<T> t){return t.cast(t==android.app.AlarmManager.class ? TestState.alarm : TestState.jobs);}
}''',
"android/content/TestState.java": r'''package android.content;
public class TestState {
 public static android.app.AlarmManager alarm=new android.app.AlarmManager();
 public static android.app.job.JobScheduler jobs=new android.app.job.JobScheduler();
}''',
"android/content/ComponentName.java": r'''package android.content; public class ComponentName {public ComponentName(Context c,Class<?> t){}}''',
"android/content/Intent.java": r'''package android.content; public class Intent {
 public static final String ACTION_BOOT_COMPLETED="boot",ACTION_MY_PACKAGE_REPLACED="upgrade",ACTION_TIME_CHANGED="time";
 String a; public Intent(){} public Intent(Context c,Class<?> t){} public Intent setAction(String a){this.a=a;return this;} public String getAction(){return a;}
}''',
"android/content/BroadcastReceiver.java": r'''package android.content; public abstract class BroadcastReceiver {public abstract void onReceive(Context c,Intent i);}''',
"android/app/PendingIntent.java": r'''package android.app; import android.content.*;
public class PendingIntent {public static final int FLAG_IMMUTABLE=1,FLAG_UPDATE_CURRENT=2; public static PendingIntent getBroadcast(Context c,int id,Intent i,int f){return new PendingIntent();}}''',
"android/app/AlarmManager.java": r'''package android.app; public class AlarmManager {public static final int ELAPSED_REALTIME_WAKEUP=2; public int armed,cancelled; public long at; public void cancel(PendingIntent p){cancelled++;} public void setAndAllowWhileIdle(int t,long at,PendingIntent p){armed++;this.at=at;}}''',
"android/os/SystemClock.java": r'''package android.os; public class SystemClock {public static long elapsedRealtime(){return 1000;}}''',
"android/os/Looper.java": r'''package android.os; public class Looper {public static Looper getMainLooper(){return new Looper();}}''',
"android/os/Handler.java": r'''package android.os; import java.util.*;
public class Handler {public static final List<Runnable> delayed=new ArrayList<>(); static final java.util.concurrent.ConcurrentLinkedQueue<Runnable> immediate=new java.util.concurrent.ConcurrentLinkedQueue<>();
public Handler(Looper l){} public boolean post(Runnable r){immediate.add(r);return true;} public boolean postDelayed(Runnable r,long t){delayed.add(r);return true;}
public void removeCallbacks(Runnable r){delayed.removeIf(x->x==r);immediate.removeIf(x->x==r);}
public static void drain(){Runnable r;while((r=immediate.poll())!=null)r.run();}
public static void fire(){Runnable r=delayed.remove(0);r.run();}
}''',
"android/app/job/JobParameters.java": r'''package android.app.job; public class JobParameters {public android.os.PersistableBundle getExtras(){return new android.os.PersistableBundle();}public int getJobId(){return 21;}}''',
"android/app/job/JobInfo.java": r'''package android.app.job; import android.content.*;
public class JobInfo {public static final int NETWORK_TYPE_ANY=1; public boolean urgent,persisted;public int network;
public boolean isExpedited(){return urgent;}
public static class Builder {JobInfo j=new JobInfo(); public Builder(int i,ComponentName c){} public Builder setRequiredNetworkType(int t){j.network=t;return this;}
public Builder setExtras(android.os.PersistableBundle b){return this;}public Builder setPersisted(boolean b){j.persisted=b;return this;} public Builder setExpedited(boolean b){j.urgent=b;return this;} public JobInfo build(){return j;}}
}''',
"android/app/job/JobScheduler.java": r'''package android.app.job;
public class JobScheduler {public static final int RESULT_FAILURE=0,RESULT_SUCCESS=1;public JobInfo pending;public boolean rejectUrgent,rejectAll,dropOnReject;public int schedules,cancels;
public JobInfo getPendingJob(int id){return pending;} public void cancel(int id){cancels++;pending=null;}
public int schedule(JobInfo j){schedules++;if(rejectAll || (rejectUrgent&&j.urgent)){if(dropOnReject)pending=null;return 0;}pending=j;return 1;}
}''',
"android/app/job/JobService.java": r'''package android.app.job; import java.util.*;
public abstract class JobService extends android.content.Context {public final List<JobParameters> finished=new ArrayList<>();
public abstract boolean onStartJob(JobParameters p);public abstract boolean onStopJob(JobParameters p);public void jobFinished(JobParameters p,boolean retry){finished.add(p);}}
''',
"android/appwidget/AppWidgetManager.java": r'''package android.appwidget; import android.content.*; public class AppWidgetManager {public static AppWidgetManager getInstance(Context c){return new AppWidgetManager();}public int[] getAppWidgetIds(ComponentName n){return new int[0];}}''',
"com/shwan/quotaglass/Store.java": r'''package com.shwan.quotaglass; import android.content.Context;import java.util.*;
public class Store {static final Pref pref=new Pref();public static Pref p(Context c){return pref;}
public static class Pref {Map<String,Object> m=new HashMap<>();public boolean getBoolean(String k,boolean d){return (Boolean)m.getOrDefault(k,d);} public int getInt(String k,int d){return (Integer)m.getOrDefault(k,d);}public long getLong(String k,long d){return (Long)m.getOrDefault(k,d);}public Pref edit(){return this;}public Pref putLong(String k,long v){m.put(k,v);return this;}public Pref putBoolean(String k,boolean v){m.put(k,v);return this;}public Pref putInt(String k,int v){m.put(k,v);return this;}public Pref putString(String k,String v){m.put(k,v);return this;}public Pref remove(String k){m.remove(k);return this;}public void apply(){}}
}''',
"com/shwan/quotaglass/Surfaces.java": r'''package com.shwan.quotaglass;public class Surfaces {static int failures;static void result(android.content.Context c,String s){failures++;}}''',
"com/shwan/quotaglass/QuotaWidget.java": r'''package com.shwan.quotaglass;public class QuotaWidget {static int updates;public void onUpdate(android.content.Context c,android.appwidget.AppWidgetManager m,int[] ids){updates++;}}''',
"com/shwan/quotaglass/repository/QuotaRepository.java": r'''package com.shwan.quotaglass.repository;public class QuotaRepository {public static class Receipt {}}''',
"com/shwan/quotaglass/QueryClient.java": r'''package com.shwan.quotaglass;
import java.util.concurrent.*;
public class QueryClient {
static final Object LOCK=new Object();static volatile int calls,feedback;
static volatile CountDownLatch entered,release;
static com.shwan.quotaglass.repository.QuotaRepository.Receipt queryIf(android.content.Context c,boolean announce,java.util.function.BooleanSupplier allowed){synchronized(LOCK){if(!allowed.getAsBoolean())return null;return query(c,announce);}}
static com.shwan.quotaglass.repository.QuotaRepository.Receipt query(android.content.Context c,boolean announce){
 calls++; if(entered!=null)entered.countDown();try{if(release!=null&&!release.await(3,TimeUnit.SECONDS))throw new AssertionError("release timed out");}catch(InterruptedException e){throw new AssertionError(e);}
 Store.p(c).edit().putLong("query_at",System.currentTimeMillis()).apply();
 return new com.shwan.quotaglass.repository.QuotaRepository.Receipt();
}
static void feedback(android.content.Context c,com.shwan.quotaglass.repository.QuotaRepository.Receipt r){feedback++;}
}''',
"com/shwan/quotaglass/SchedulingRegression.java": r'''package com.shwan.quotaglass;
import android.content.*;import android.app.job.*;import android.os.Handler;import java.util.concurrent.*;
public class SchedulingRegression {
static int checks;static Context c=new Context();
static void check(boolean b,String message){checks++;if(!b)throw new AssertionError(message);}
static void reset(){MonitorRuntime.blocked=0;MonitorRuntime.report=0;MonitorRuntime.due=false;MonitorRuntime.scheduled=0;MonitorRuntime.span=0;Vault.ready=true;ScheduleReceiver.pause();Store.pref.m.clear();TestState.jobs=new JobScheduler();TestState.alarm=new android.app.AlarmManager();Store.p(c).edit().putBoolean("setup",true).putBoolean("poll",true).putInt("interval",5).putLong("query_at",System.currentTimeMillis()).apply();QueryClient.calls=QueryClient.feedback=0;QueryClient.entered=QueryClient.release=null;Surfaces.failures=0;}
static void overdue(){Store.p(c).edit().putLong("next",System.currentTimeMillis()-1).putLong("regular_next",System.currentTimeMillis()-1).apply();}
static void idle()throws Exception{long limit=System.currentTimeMillis()+3000;while(QueryJob.running()&&System.currentTimeMillis()<limit){Handler.drain();Thread.yield();}check(!QueryJob.running(),"worker termination timeout");Handler.drain();}
public static void main(String[] args)throws Exception {
 reset();ScheduleReceiver.plan(c);long first=Store.p(c).getLong("next",0);check(first>System.currentTimeMillis(),"first interval");check(Handler.delayed.isEmpty(),"no background Handler");
 ScheduleReceiver.resume(c);check(Store.p(c).getLong("next",0)==first,"resume preserves deadline");check(Handler.delayed.size()==1,"foreground one deadline");ScheduleReceiver.pause();check(Handler.delayed.isEmpty(),"pause removes callback");check(TestState.alarm.armed>0,"alarm survives pause");
 reset();overdue();ScheduleReceiver.resume(c);check(TestState.jobs.schedules==1,"overdue resume queues one");check(TestState.jobs.pending.urgent&&TestState.jobs.pending.persisted&&TestState.jobs.pending.network==1,"expedited persistent network job");
 long next=Store.p(c).getLong("next",0);new ScheduleReceiver().onReceive(c,new Intent().setAction(ScheduleReceiver.POLL));check(TestState.jobs.schedules==1,"alarm/front dedup");check(Store.p(c).getLong("next",0)==next,"duplicate preserves deadline");
 overdue();Handler.fire();check(TestState.jobs.schedules==1,"queued job not replaced at next interval");
 reset();Store.p(c).edit().putLong("next",System.currentTimeMillis()+300000).putLong("query_at",System.currentTimeMillis()-600000).apply();ScheduleReceiver.resume(c);check(TestState.jobs.schedules==1,"stale snapshot despite future legacy next");
 reset();overdue();TestState.jobs.rejectUrgent=true;new ScheduleReceiver().onReceive(c,new Intent().setAction(ScheduleReceiver.POLL));check(TestState.jobs.schedules==2&&!TestState.jobs.pending.urgent,"quota fallback");JobInfo queued=TestState.jobs.pending;overdue();new ScheduleReceiver().onReceive(c,new Intent().setAction(ScheduleReceiver.POLL));check(TestState.jobs.schedules==3&&TestState.jobs.pending==queued,"offline queued work preserved on rejected promotion");
 ScheduleReceiver.resume(c);Store.p(c).edit().putLong("query_at",System.currentTimeMillis()-600000).apply();ScheduleReceiver.resume(c);check(TestState.jobs.pending==queued,"failed promotion preserves pending normal");
 TestState.jobs.rejectUrgent=false;ScheduleReceiver.pause();overdue();new ScheduleReceiver().onReceive(c,new Intent().setAction(ScheduleReceiver.POLL));check(TestState.jobs.pending.urgent,"background promotes ordinary pending after quota recovery");
 reset();TestState.jobs.rejectUrgent=true;overdue();ScheduleReceiver.ensure(c,false);TestState.jobs.dropOnReject=true;Store.p(c).edit().putLong("query_at",System.currentTimeMillis()-600000).apply();ScheduleReceiver.resume(c);check(TestState.jobs.pending!=null&&!TestState.jobs.pending.urgent,"fallback also survives failed replacement dropping job");
 reset();overdue();TestState.jobs.rejectAll=true;new ScheduleReceiver().onReceive(c,new Intent().setAction(ScheduleReceiver.POLL));check(Surfaces.failures==1&&TestState.jobs.pending==null,"both failures surfaced");
 reset();ScheduleReceiver.resume(c);overdue();ScheduleReceiver.ensure(c,false);Store.p(c).edit().putBoolean("poll",false).apply();ScheduleReceiver.plan(c);check(TestState.jobs.pending==null&&Handler.delayed.isEmpty()&&Store.p(c).getLong("next",0)==0,"disable clears alarm/job/callback");
 reset();Store.p(c).edit().putBoolean("setup",false).apply();overdue();new ScheduleReceiver().onReceive(c,new Intent().setAction(ScheduleReceiver.POLL));check(TestState.jobs.schedules==0,"setup gate");
 reset();overdue();new ScheduleReceiver().onReceive(c,new Intent().setAction(Intent.ACTION_BOOT_COMPLETED));check(TestState.jobs.schedules==1,"boot catchup");
 reset();overdue();int updates=QuotaWidget.updates;new ScheduleReceiver().onReceive(c,new Intent().setAction(Intent.ACTION_MY_PACKAGE_REPLACED));check(TestState.jobs.schedules==1&&QuotaWidget.updates==updates+1,"upgrade catchup and widget");
 reset();Store.p(c).edit().putLong("next",System.currentTimeMillis()+900000).apply();new ScheduleReceiver().onReceive(c,new Intent().setAction(Intent.ACTION_TIME_CHANGED));check(Store.p(c).getLong("next",0)<=System.currentTimeMillis()+300000,"clock correction clamps");
 for(int minutes:ScheduleReceiver.MINUTES){reset();Store.p(c).edit().putInt("interval",minutes).apply();ScheduleReceiver.plan(c);long distance=Store.p(c).getLong("next",0)-System.currentTimeMillis();check(distance>=minutes*60000L-1000&&distance<=minutes*60000L,"interval "+minutes);}
 reset();QueryJob job=new QueryJob();JobParameters stopped=new JobParameters();
 synchronized(QueryClient.LOCK){job.onStartJob(stopped);check(QueryJob.running(),"active guard");check(job.onStopJob(new JobParameters()),"system stop with reparceled parameters retries");}
 idle();check(QueryClient.calls==0&&job.finished.isEmpty(),"stopped waiting worker never queries/finishes");
 reset();QueryClient.entered=new CountDownLatch(1);QueryClient.release=new CountDownLatch(1);JobParameters old=new JobParameters(),current=new JobParameters();job=new QueryJob();job.onStartJob(old);check(QueryClient.entered.await(3,TimeUnit.SECONDS),"old query began");
 check(job.onStopJob(old),"interrupted old retry");job.onStartJob(current);QueryClient.release.countDown();idle();check(QueryClient.calls==2&&QueryClient.feedback==1,"only current run feedback");check(job.finished.size()==1&&job.finished.get(0)==current,"old completion cannot finish new job");
 reset();job=new QueryJob();JobParameters disabled=new JobParameters();synchronized(QueryClient.LOCK){job.onStartJob(disabled);Store.p(c).edit().putBoolean("poll",false).apply();check(!job.onStopJob(disabled),"explicit off does not retry");}idle();check(QueryClient.calls==0,"disabled waiting worker never starts");
 reset();QueryClient.entered=new CountDownLatch(1);QueryClient.release=new CountDownLatch(1);job=new QueryJob();JobParameters runningJob=new JobParameters();job.onStartJob(runningJob);check(QueryClient.entered.await(3,TimeUnit.SECONDS),"running request entered");overdue();ScheduleReceiver.resume(c);check(TestState.jobs.schedules==0,"do not replace executing job");QueryClient.release.countDown();idle();
 reset();job=new QueryJob();JobParameters success=new JobParameters();job.onStartJob(success);idle();check(QueryClient.calls==1&&QueryClient.feedback==1&&job.finished.contains(success),"automatic execution+feedback+completion");
 reset();MonitorRuntime.span=5;Store.p(c).edit().putInt("interval",15).apply();ScheduleReceiver.completed(c);
 check(Store.p(c).getLong("next",0)<=System.currentTimeMillis()+300000,"adaptive completion uses active deadline");
 check(Store.p(c).getInt("interval",0)==15,"adaptive scheduler preserves regular preference");
 reset();MonitorRuntime.blocked=System.currentTimeMillis()+1800000;overdue();ScheduleReceiver.ensure(c,true);
 check(TestState.jobs.schedules==0&&Store.p(c).getLong("next",0)==MonitorRuntime.blocked,"backoff gates foreground catch-up");
 reset();MonitorRuntime.blocked=Long.MAX_VALUE;overdue();ScheduleReceiver.ensure(c,true);
 check(TestState.jobs.schedules==0&&Handler.delayed.isEmpty()&&Store.p(c).getLong("next",0)==0,"authentication blocks periodic retries");
 reset();Vault.ready=false;overdue();ScheduleReceiver.ensure(c,true);
 check(TestState.jobs.schedules==0&&Store.p(c).getLong("next",0)==0,"missing credentials cannot schedule HTTP");
 reset();Store.p(c).edit().putInt("interval",60).putLong("query_at",System.currentTimeMillis()).apply();MonitorRuntime.report=System.currentTimeMillis()+300000;ScheduleReceiver.plan(c);
 check(Store.p(c).getLong("regular_next",0)>System.currentTimeMillis()+3500000&&Store.p(c).getLong("next",0)==MonitorRuntime.report,"periodic alarm and regular deadline remain distinct");
 MonitorRuntime.due=true;ScheduleReceiver.ensure(c,false);check(TestState.jobs.schedules==1&&MonitorRuntime.scheduled==1,"due periodic queues through common job even fresh regular query");
 ScheduleReceiver.pause();System.out.println("SchedulingRegression "+checks+" assertions passed (recording Android substitutes; no OEM timing claim)");
}
}'''
}
files["com/shwan/quotaglass/QuotaRecovery.java"]="package com.shwan.quotaglass;final class QuotaRecovery {static void sync(android.content.Context c){}}"
for name, content in files.items():
    p = base/name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding="utf-8")
sources = list(base.rglob("*.java")) + [root/"src/com/shwan/quotaglass"/name for name in ["ScheduleReceiver.java","QueryJob.java","core/RefreshPolicy.java"]]
out.mkdir(parents=True,exist_ok=True)
subprocess.run(["java","-jar",str(root.parent/"toolchain/ecj.jar"),"-source","8","-target","8","-proc:none","-d",str(out),*[str(p) for p in sources]],check=True)
subprocess.run(["java","-cp",str(out),"com.shwan.quotaglass.SchedulingRegression"],check=True)
