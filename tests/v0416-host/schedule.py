"""Actual scheduler/job plus extracted admission predicate; recording Android services, no OEM claim."""
from pathlib import Path
import subprocess, sys, shutil
root=Path(__file__).resolve().parents[2]
baseline='--baseline' in sys.argv
production=Path(sys.argv[-1]) if baseline else root
scope={'__file__':str(root/'tests/verify_v0396.py')}
exec((root/'tests/verify_v0396.py').read_text(encoding="utf-8").split('for name, content in files.items():')[0],scope)
files=scope['files']
source=(root/'src/com/shwan/quotaglass/MonitorRuntime.java').read_text(encoding="utf-8")
start=source.index('    static boolean scheduledQueryNeeded(');end=source.index('\n    static int effectiveInterval',start)
files['com/shwan/quotaglass/MonitorRuntime.java']=files['com/shwan/quotaglass/MonitorRuntime.java'].replace('static boolean scheduledQueryNeeded(android.content.Context c,long expected){return true;}',source[start:end].replace("Context c", "android.content.Context c"))
files['android/app/job/JobParameters.java']='package android.app.job;public class JobParameters {public android.os.PersistableBundle extras=new android.os.PersistableBundle();public android.os.PersistableBundle getExtras(){return extras;}public int getJobId(){return 21;}}'
files['android/app/job/JobInfo.java']=files['android/app/job/JobInfo.java'].replace('public boolean urgent,persisted;','public android.os.PersistableBundle extras;public boolean urgent,persisted;').replace('setExtras(android.os.PersistableBundle b){return this;}','setExtras(android.os.PersistableBundle b){j.extras=b;return this;}')
files['com/shwan/quotaglass/SchedulingRegression.java']=r'''package com.shwan.quotaglass;
import android.content.*;import android.app.job.*;import android.os.*;import java.util.concurrent.*;
public class SchedulingRegression {
static int checks;static Context c=new Context();static boolean baseline;
static void check(boolean v,String s){checks++;if(!v)throw new AssertionError(s);}
static void reset(){Store.pref.m.clear();MonitorRuntime.span=0;MonitorRuntime.due=false;MonitorRuntime.report=0;MonitorRuntime.blocked=0;Vault.ready=true;ScheduleReceiver.pause();TestState.jobs=new JobScheduler();TestState.alarm=new android.app.AlarmManager();QueryClient.calls=QueryClient.feedback=0;QueryClient.entered=QueryClient.release=null;Store.p(c).edit().putBoolean("setup",true).putBoolean("poll",true).putInt("interval",15).putLong("query_at",System.currentTimeMillis()-1000).apply();}
static void idle()throws Exception{long until=System.currentTimeMillis()+3000;while(QueryJob.running()&&System.currentTimeMillis()<until){Handler.drain();Thread.yield();}Handler.drain();check(!QueryJob.running(),"worker finishes");}
static JobParameters ticket(long expected){JobParameters p=new JobParameters();p.extras.putLong("expected_query_at",expected);return p;}
public static void main(String[] args)throws Exception{baseline=args.length>0;
reset();long old=Store.p(c).getLong("query_at",0);Store.p(c).edit().putLong("regular_next",System.currentTimeMillis()-1).apply();ScheduleReceiver.ensure(c,false);JobInfo queued=TestState.jobs.pending;check(queued!=null,"due query queued");
if(!baseline)check(queued.extras!=null&&queued.extras.getLong("expected_query_at",-1)==old,"queue preserves pre-request observation ticket");
Store.p(c).edit().putLong("query_at",old+1000).apply();QueryJob job=new QueryJob();JobParameters p=ticket(old);job.onStartJob(p);idle();
if(baseline){check(QueryClient.calls==1,"baseline repeats HTTP after newer manual completion");System.out.println("PASS baseline witness: queued old job still requests after manual result");return;}
check(QueryClient.calls==0&&QueryClient.feedback==0&&job.finished.contains(p),"new manual result satisfies queued work without HTTP or duplicate feedback");
reset();old=Store.p(c).getLong("query_at",0);job=new QueryJob();p=ticket(old);synchronized(QueryClient.LOCK){job.onStartJob(p);Store.p(c).edit().putLong("query_at",old+1000).apply();}idle();check(QueryClient.calls==0,"validity rechecked after waiting for query lock");
reset();old=Store.p(c).getLong("query_at",0);job=new QueryJob();job.onStartJob(ticket(old));idle();check(QueryClient.calls==1&&QueryClient.feedback==1,"unchanged ticket performs regular query once");
reset();old=Store.p(c).getLong("query_at",0);Store.p(c).edit().putLong("query_at",old+1000).apply();MonitorRuntime.due=true;job=new QueryJob();job.onStartJob(ticket(old));idle();check(QueryClient.calls==1,"independent due broadcast still requests fresh round data");
reset();old=Store.p(c).getLong("query_at",0);Store.p(c).edit().putLong("query_at",old-3600000).apply();job=new QueryJob();job.onStartJob(ticket(old));idle();check(QueryClient.calls==1,"genuinely stale cache does not suppress delayed job");
reset();job=new QueryJob();job.onStartJob(new JobParameters());idle();check(QueryClient.calls==0,"legacy persisted job coalesces fresh completed result");
reset();Store.p(c).edit().putLong("query_at",0).apply();job=new QueryJob();job.onStartJob(new JobParameters());idle();check(QueryClient.calls==1,"legacy job without data still queries");
reset();Store.p(c).edit().putBoolean("poll",false).apply();job=new QueryJob();job.onStartJob(ticket(0));idle();check(QueryClient.calls==0,"automatic-off prevents even periodic job requests");
reset();TestState.jobs.rejectUrgent=true;old=Store.p(c).getLong("query_at",0);Store.p(c).edit().putLong("regular_next",System.currentTimeMillis()-1).apply();ScheduleReceiver.ensure(c,false);check(!TestState.jobs.pending.urgent&&TestState.jobs.pending.extras.getLong("expected_query_at",-1)==old,"fallback preserves same observation ticket");
System.out.println("PASS queued query coordination "+checks+" checks; scheduler/job sources and admission excerpt, recording services");}}
'''
base=root/'build'/('v0416-schedule-baseline-src' if baseline else 'v0416-schedule-src');shutil.rmtree(base,ignore_errors=True)
for name,content in files.items():
 p=base/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(content, encoding="utf-8")
out=root/'build'/('v0416-schedule-baseline' if baseline else 'v0416-schedule');out.mkdir(exist_ok=True)
sources=list(base.rglob('*.java'))+[production/'src/com/shwan/quotaglass'/n for n in ['ScheduleReceiver.java','QueryJob.java','core/RefreshPolicy.java']]
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(out),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(out),'com.shwan.quotaglass.SchedulingRegression']+(['baseline'] if baseline else []),check=True)
