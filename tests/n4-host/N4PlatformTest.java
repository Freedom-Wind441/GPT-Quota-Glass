package com.shwan.quotaglass;

import android.os.*;
import com.shwan.quotaglass.core.*;
import com.shwan.quotaglass.repository.QuotaRepository;
import java.util.*;
import java.net.*;
import java.security.*;
import java.util.concurrent.*;

/** Production HTTP/cache/monitor/notifier; explicit recording Android and history boundary substitutes. */
public class N4PlatformTest {
    static int checks;
    static final String A = "openai:codex:primary", B = "openai:codex:secondary";
    static void check(boolean value, String why) { checks++; if (!value) throw new AssertionError(why); }
    static void tick(int minutes) { SystemClock.now += minutes * 60000L; }
    static QuotaSnapshot.Period p(String id, double value, long reset) {
        return new QuotaSnapshot.Period(id, OptionalLong.of(id.equals(A)?18000:604800), OptionalDouble.of(value),
                OptionalLong.of(reset), OptionalLong.of(MonitorRuntime.now()), QuotaSnapshot.State.KNOWN,
                QuotaSnapshot.Source.ACCOUNT_API, QuotaSnapshot.Freshness.FRESH);
    }
    static QuotaRepository.Receipt accepted(MainActivity c, double a, double b, long cycle) {
        List<QuotaSnapshot.Period> values=Arrays.asList(p(A,a,cycle),p(B,b,cycle+604800000L));
        QuotaRepository.Receipt r=new AndroidQuotaCache(c).commit(QueryState.generation(c),
                new QuotaRepository.Batch("openai:codex:",values,Store.snapshot(c,MonitorRuntime.now()).account),QuotaSnapshot.Error.NONE,MonitorRuntime.now());
        r=new QuotaRepository.Receipt(r.generation,r.version,r.snapshot,values,0);
        MonitorRuntime.completed(c,r);return r;
    }
    static void setup(MainActivity c) throws Exception {
        ArchitectureRegression.setup(c);
        Store.p(c).edit().putBoolean("setup",true).putBoolean("poll",true)
                .putBoolean(MonitorRuntime.ENABLED,true).putBoolean(MonitorRuntime.ALERTS,true)
                .putInt("interval",15).putInt(MonitorRuntime.INTERVAL,5).apply();
        c.manager.active.clear(); c.manager.channels.clear(); c.manager.enabled=true; c.manager.failNotify=-1; c.manager.posts=0;
    }
    public static void main(String[] args) throws Exception {
        Security.addProvider(new HostSafety.Provider());
        URL.setURLStreamHandlerFactory(protocol -> "https".equals(protocol) ? new URLStreamHandler() {
            protected URLConnection openConnection(URL url) { return new SafetyRegression.Connection(url); }
        } : null);
        MainActivity c=new MainActivity();setup(c);long cycle=MonitorRuntime.now()+18000000L;
        accepted(c,.8,.9,cycle);check(c.manager.posts==0,"baseline sends no consumption message");
        tick(5);accepted(c,.79,.89,cycle);
        check(c.manager.active.containsKey(84),"first decline sends one combined message");
        check(c.manager.posts==1,"two windows combine into one publication");
        check(c.manager.active.get(84).text.contains("79") && c.manager.active.get(84).text.contains("89"),"both window values remain distinct");
        check(MonitorRuntime.effectiveInterval(c)==5 && Store.p(c).getInt("interval",0)==15,"active interval never overwrites regular preference");
        check(MonitorRuntime.load(c).lastPosted>0,"posted baseline survives serialization and reload");
        tick(1);accepted(c,.70,.88,cycle);check(c.manager.posts==1,"cooldown accumulates without another message");
        tick(4);accepted(c,.69,.88,cycle);check(c.manager.posts==2,"next valid sample reports full pending decline once");
        check(Math.abs(MonitorRuntime.load(c).windows.get(A).reported-.69)<1e-9,"accepted publication advances precise baseline");
        c.manager.failNotify=84;tick(5);accepted(c,.60,.88,cycle);
        check(Math.abs(MonitorRuntime.load(c).windows.get(A).reported-.69)<1e-9,"failed notify does not consume decline baseline");
        c.manager.failNotify=-1;tick(5);accepted(c,.59,.88,cycle);
        check(c.manager.posts==3,"pending decline retries after notify failure");
        c.manager.enabled=false;tick(5);accepted(c,.50,.88,cycle);
        check(Math.abs(MonitorRuntime.load(c).windows.get(A).reported-.59)<1e-9,"permission denial retains unannounced decline");
        c.manager.enabled=true;tick(5);accepted(c,.49,.88,cycle);check(c.manager.posts==4,"permission restoration uses fresh valid observation");
        tick(5);accepted(c,.10,.10,cycle);check(c.manager.posts==5,"both low windows and consumption merge into one risk message");
        check(Store.p(c).getBoolean("low_latched_id_"+A,false) && Store.p(c).getBoolean("low_latched_id_"+B,false),"risk publication updates both independent latches");
        tick(5);accepted(c,.10,.10,cycle);tick(5);accepted(c,.10,.10,cycle);tick(5);accepted(c,.10,.10,cycle);
        check(MonitorRuntime.effectiveInterval(c)==15,"three quiet observations restore regular interval");
        QuotaRepository.Receipt old=accepted(c,.09,.10,cycle);
        Vault.save(c,"eyJhbGciOiAiUlMyNTYifQ.eyJzdWIiOiAic3ludGhldGljLW90aGVyLWFjY291bnQtbm90LWEtcmVhbC10b2tlbiIsICJleHAiOiA0MTAyNDQ0ODAwfQ.c3ludGhldGlj");
        int posts=c.manager.posts;MonitorRuntime.completed(c,old);
        check(c.manager.posts==posts && !Store.p(c).contains(MonitorRuntime.STATE),"old account receipt cannot restore state or notify");
        setup(c);cycle=MonitorRuntime.now()+18000000L;accepted(c,.8,.9,cycle);tick(5);accepted(c,.79,.9,cycle);
        Store.p(c).edit().putBoolean("poll",false).apply();posts=c.manager.posts;tick(5);accepted(c,.7,.8,cycle);
        check(c.manager.posts==posts && MonitorRuntime.effectiveInterval(c)==15,"automatic-query off stops monitoring and announcements");
        setup(c);SafetyRegression.paths.clear();SafetyRegression.entered=new CountDownLatch(1);SafetyRegression.release=new CountDownLatch(1);
        Thread first=new Thread(()->QueryClient.query(c,false)),second=new Thread(()->QueryClient.query(c,false));
        first.start();check(SafetyRegression.entered.await(2,TimeUnit.SECONDS),"first actual HTTP fixture begins");second.start();
        long timeout=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
        while(second.getState()!=Thread.State.WAITING && System.nanoTime()<timeout)Thread.yield();
        check(second.getState()==Thread.State.WAITING,"overlapping request joins in-flight result");
        SafetyRegression.release.countDown();first.join(3000);second.join(3000);
        check(!first.isAlive()&&!second.isAlive()&&SafetyRegression.paths.size()==1,"overlap fetches once through production client");
        SafetyRegression.entered=SafetyRegression.release=null;SafetyRegression.paths.clear();SafetyRegression.code=429;
        QuotaRepository.Receipt failure=QueryClient.query(c,false);
        check(failure.snapshot.error==QuotaSnapshot.Error.RATE_LIMITED,"429 remains correctly classified");
        check(QueryClient.query(c,false)==null && SafetyRegression.paths.size()==1,"backoff prevents second HTTP on generic/background path");
        MonitorRuntime.resetBaselines(c);check(QueryClient.query(c,false)==null,"preference/history baseline reset does not erase retry protection");
        tick(16);SafetyRegression.code=200;check(QueryClient.query(c,false)!=null,"successful retry after wait is accepted");
        check(MonitorRuntime.blockedUntil(c)==0,"successful retry clears backoff");
        check(QueryClient.retryAfter("999999999999")==86400000L && QueryClient.retryAfter("broken")==0,"Retry-After bounds malformed and excessive values");
        check(!ConsumptionMonitor.usable(QueryClient.query(c,false).observations.get(0)),"missing reset response displays but cannot trigger consumption");
        setup(c);cycle=MonitorRuntime.now()+18000000L;accepted(c,.8,.9,cycle);tick(5);
        c.manager.channels.put("consumption_quota",new android.app.NotificationChannel("consumption_quota","disabled",0));
        posts=c.manager.posts;accepted(c,.79,.9,cycle);
        check(c.manager.posts==posts&&MonitorRuntime.load(c).lastPosted==0,"disabled consumption channel does not mark a reminder sent");
        c.manager.channels.remove("consumption_quota");tick(5);accepted(c,.78,.9,cycle);
        check(c.manager.posts==posts+1,"channel restoration can deliver unannounced decline");
        tick(5);c.manager.channels.put("low_quota",new android.app.NotificationChannel("low_quota","disabled",0));
        accepted(c,.10,.9,cycle);
        check(!Store.p(c).getBoolean("low_latched_id_"+A,false),"disabled low channel does not consume risk latch");
        check(c.manager.active.get(84).title.contains("消耗"),"eligible consumption channel survives disabled risk channel");
        setup(c);cycle=MonitorRuntime.now()+18000000L;accepted(c,.8,.9,cycle);tick(5);c.prefs.failCommit=true;
        QuotaRepository.Receipt valid=accepted(c,.79,.9,cycle);
        check(valid.snapshot.error==QuotaSnapshot.Error.NONE&&c.manager.posts==0,"monitor persistence failure cannot fail quota query or publish untracked message");
        c.prefs.failCommit=false;
        MonitorRuntime.clockChanged(c);
        check(MonitorRuntime.load(c).windows.isEmpty()&&MonitorRuntime.load(c).lastPosted==MonitorRuntime.now(),"clock adjustment resets baselines with a bounded notification cooldown");
        setup(c);SafetyRegression.code=401;QueryClient.query(c,false);SafetyRegression.paths.clear();
        check(MonitorRuntime.blockedUntil(c)==Long.MAX_VALUE&&QueryClient.query(c,false)==null&&SafetyRegression.paths.isEmpty(),"confirmed expired authentication stops repeated HTTP");
        Vault.save(c,"eyJhbGciOiAiUlMyNTYifQ.eyJzdWIiOiAic3ludGhldGljLXJlY29ubmVjdGVkLWFjY291bnQtbm90LWEtcmVhbC10b2tlbiIsICJleHAiOiA0MTAyNDQ0ODAwfQ.c3ludGhldGlj");SafetyRegression.code=200;
        check(QueryClient.query(c,false)!=null,"new connection clears authentication wait");
        Store.p(c).edit().putString(MonitorRuntime.STATE,"broken-state").apply();
        check(MonitorRuntime.load(c).waiting&&MonitorRuntime.load(c).windows.isEmpty(),"malformed durable state safely waits for new baseline");
        setup(c);Store.p(c).edit().putBoolean(MonitorRuntime.ENABLED,false).putBoolean(MonitorRuntime.PERIODIC,true).putInt(MonitorRuntime.PERIODIC_INTERVAL,60).apply();
        MonitorRuntime.periodicChanged(c);cycle=MonitorRuntime.now()+18000000L;long deadline=MonitorRuntime.load(c).broadcastNext;
        tick(59);accepted(c,.8,.9,cycle);check(c.manager.posts==0&&MonitorRuntime.load(c).broadcastNext==deadline,"early manual query cannot postpone independent report");
        tick(1);check(MonitorRuntime.reportQueryDue(c),"periodic query deadline is independent of recent manual data");MonitorRuntime.reportQueryScheduled(c);check(!MonitorRuntime.reportQueryDue(c),"queued offline query retry is bounded");accepted(c,.8,.9,cycle);check(c.manager.posts==1&&c.manager.active.get(84).title.equals("定期额度播报"),"periodic-only broadcasts unchanged fresh values");
        check(MonitorRuntime.load(c).windows.isEmpty(),"periodic does not silently enable adaptive comparisons");
        check(MonitorRuntime.load(c).broadcastNext==deadline+3600000L,"accepted periodic preserves cadence");
        BackupRestore.apply(c,new org.json.JSONObject().put("format",1).put("config",new org.json.JSONObject().put("periodic_interval",5)));
        check(MonitorRuntime.load(c).broadcastNext==MonitorRuntime.now()+300000L,"configuration restore resets changed periodic cadence without changing account");
        Store.p(c).edit().putInt(MonitorRuntime.PERIODIC_INTERVAL,5).apply();MonitorRuntime.periodicChanged(c);tick(5);
        QuotaRepository.Receipt err=new AndroidQuotaCache(c).commit(QueryState.generation(c),null,QuotaSnapshot.Error.NETWORK,MonitorRuntime.now());
        MonitorRuntime.completed(c,err);check(c.manager.active.get(84).title.contains("未更新")&&!c.manager.active.get(84).text.contains("80%"),"failed report never presents cached value as fresh");
        setup(c);Store.p(c).edit().putBoolean(MonitorRuntime.PERIODIC,true).putInt(MonitorRuntime.PERIODIC_INTERVAL,5).apply();MonitorRuntime.periodicChanged(c);cycle=MonitorRuntime.now()+18000000L;accepted(c,.8,.9,cycle);tick(5);accepted(c,.1,.1,cycle);
        check(c.manager.posts==1&&c.manager.active.get(84).title.equals("剩余额度较低"),"periodic, two consume windows and risk combine once with risk priority");
        check(MonitorRuntime.load(c).broadcastNext>MonitorRuntime.now()&&MonitorRuntime.load(c).windows.get(A).reported==.1,"merged success advances independent baselines");
        setup(c);Store.p(c).edit().putBoolean(MonitorRuntime.ENABLED,false).putBoolean(MonitorRuntime.PERIODIC,true).putInt(MonitorRuntime.PERIODIC_INTERVAL,5).apply();MonitorRuntime.periodicChanged(c);cycle=MonitorRuntime.now()+18000000L;deadline=MonitorRuntime.load(c).broadcastNext;c.manager.failNotify=84;tick(5);accepted(c,.8,.9,cycle);
        check(MonitorRuntime.load(c).broadcastNext==deadline,"failed notification retains periodic due deadline");c.manager.failNotify=-1;tick(5);accepted(c,.8,.9,cycle);check(c.manager.posts==1,"fresh periodic retry succeeds once after cooldown");
        Store.p(c).edit().putString("query_auth_state","EXPIRED").putString(MonitorRuntime.STATE,"broken-state").apply();check(MonitorRuntime.blockedUntil(c)==Long.MAX_VALUE,"corrupt reducer does not erase confirmed expired authentication");
        setup(c);Store.p(c).edit().putBoolean(MonitorRuntime.PERIODIC,false).apply();SafetyRegression.paths.clear();SafetyRegression.code=200;
        java.util.concurrent.atomic.AtomicBoolean allowed=new java.util.concurrent.atomic.AtomicBoolean(true);
        final QuotaRepository.Receipt[] results=new QuotaRepository.Receipt[2];
        Thread cancelled=new Thread(()->results[0]=QueryClient.queryIf(c,false,allowed::get));Thread manual=new Thread(()->results[1]=QueryClient.queryManual(c,false));
        synchronized(QueryClient.LOCK){cancelled.start();long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);while(cancelled.getState()!=Thread.State.BLOCKED&&System.nanoTime()<limit)Thread.yield();check(cancelled.getState()==Thread.State.BLOCKED,"job leader waits at real HTTP lock");manual.start();limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);while(manual.getState()!=Thread.State.WAITING&&System.nanoTime()<limit)Thread.yield();check(manual.getState()==Thread.State.WAITING,"manual caller shares pending job flight");allowed.set(false);}
        cancelled.join(3000);manual.join(3000);check(!cancelled.isAlive()&&!manual.isAlive()&&results[0]==null&&results[1]!=null&&SafetyRegression.paths.size()==1,"cancelled pre-HTTP job cannot swallow live manual query; exactly one fetch");
        setup(c);cycle=MonitorRuntime.now()+18000000L;accepted(c,.8,.9,cycle);tick(5);
        android.app.Notification.failBuilder=true;int replans=ScheduleReceiver.replans;accepted(c,.79,.9,cycle);
        check(ScheduleReceiver.replans==replans+1&&Store.p(c).getBoolean("monitor_notification_error",false),"builder failure is recorded and cannot skip scheduler completion");
        check(MonitorRuntime.load(c).windows.get(A).reported==.8&&MonitorRuntime.load(c).lastAttempt==MonitorRuntime.now(),"preparation failure retains baseline and bounded retry attempt");
        android.app.Notification.failBuilder=false;tick(1);accepted(c,.78,.9,cycle);check(c.manager.posts==0,"preparation failure cannot create immediate notification loop");tick(4);accepted(c,.77,.9,cycle);check(c.manager.posts==1,"fresh retry succeeds after preparation failure");
        org.json.JSONObject diag=MonitorDiagnostics.sanitized(c);check(diag.getJSONObject("counts").getLong("NOTIFICATION_FAILED")==1&&diag.getJSONObject("counts").getLong("NOTIFICATION_ACCEPTED")==1,"diagnostic distinguishes preparation failure and accepted message");
        ConsumptionMonitor.State future=MonitorRuntime.load(c);future.retryAt=MonitorRuntime.now()+900000L;future.failures=3;MonitorRuntime.save(c,future);
        org.json.JSONObject serialized=new org.json.JSONObject(Store.p(c).getString(MonitorRuntime.STATE,"{}"));long saved=serialized.getLong("saved");serialized.put("saved",saved+3600000L).put("retry",saved+4500000L);Store.p(c).edit().putString(MonitorRuntime.STATE,serialized.toString()).apply();
        check(MonitorRuntime.blockedUntil(c)==MonitorRuntime.now()+900000L&&MonitorRuntime.load(c).windows.isEmpty(),"restart after backwards wall clock preserves retry remaining and discards unsafe comparisons");
        check(MonitorRuntime.load(c).failures==3,"clock repair preserves bounded exponential-backoff stage");long rebasedRetry=MonitorRuntime.blockedUntil(c);tick(1);check(MonitorRuntime.blockedUntil(c)==rebasedRetry,"repaired wall-clock wait remains fixed instead of extending on every read");
        serialized.put("auth",true);Store.p(c).edit().putString(MonitorRuntime.STATE,serialized.toString()).apply();check(MonitorRuntime.blockedUntil(c)==Long.MAX_VALUE,"future saved state preserves authentication wait");
        setup(c);Store.p(c).edit().putBoolean(MonitorRuntime.ENABLED,false).putBoolean(MonitorRuntime.PERIODIC,true).apply();c.manager.enabled=false;
        check(MonitorRuntime.homeStatus(c).equals("定期播报受限"),"periodic-only home identifies unavailable notifications");c.manager.enabled=true;check(MonitorRuntime.homeStatus(c).contains("定期播报 · 目标60分钟"),"periodic-only home states target cadence");
        c.manager.failAccess=true;check(MonitorRuntime.nextDeadline(c,System.currentTimeMillis()+900000L)>0&&MonitorRuntime.homeStatus(c).equals("定期播报受限"),"notification service exception cannot crash home or ordinary scheduling");c.manager.failAccess=false;
        setup(c);SafetyRegression.paths.clear();SafetyRegression.entered=new CountDownLatch(1);SafetyRegression.release=new CountDownLatch(1);first=new Thread(()->QueryClient.query(c,false));second=new Thread(()->QueryClient.query(c,false));first.start();check(SafetyRegression.entered.await(2,TimeUnit.SECONDS),"diagnostic shared fixture begins");second.start();timeout=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);while(second.getState()!=Thread.State.WAITING&&System.nanoTime()<timeout)Thread.yield();check(second.getState()==Thread.State.WAITING,"diagnostic follower joins");SafetyRegression.release.countDown();first.join(3000);second.join(3000);SafetyRegression.entered=SafetyRegression.release=null;
        diag=MonitorDiagnostics.sanitized(c);check(diag.getJSONObject("counts").getLong("QUERY_STARTED")==1&&diag.getJSONObject("counts").getLong("QUERY_SUCCESS")==1,"shared query counts one actual operation and one current completion");
        for(int n=0;n<40;n++)MonitorDiagnostics.record(c,MonitorDiagnostics.Event.NOTIFICATION_BLOCKED);
        check(MonitorDiagnostics.sanitized(c).getJSONArray("events").length()==16,"local evidence ring stays bounded across events");
        String evidence=MonitorDiagnostics.report(c);check(!evidence.contains("synthetic-account")&&!evidence.contains("session")&&!evidence.contains("openai:codex")&&!evidence.contains("https://"),"diagnostic export excludes account credentials identifiers values and URLs");
        Store.p(c).edit().putString(MonitorDiagnostics.KEY,"{\"secret\":\"do-not-export\",\"events\":[{\"event\":\"QUERY_STARTED\",\"error\":\"NONE\",\"token\":\"do-not-export\"}]}" ).apply();check(!MonitorDiagnostics.report(c).contains("do-not-export"),"diagnostic sanitizes injected unknown fields instead of exporting raw preferences");
        Vault.save(c,"eyJhbGciOiAiUlMyNTYifQ.eyJzdWIiOiAic3ludGhldGljLW90aGVyLWFjY291bnQtbm90LWEtcmVhbC10b2tlbiIsICJleHAiOiA0MTAyNDQ0ODAwfQ.c3ludGhldGlj");check(!Store.p(c).contains(MonitorDiagnostics.KEY),"account replacement clears all prior operational evidence");
        System.out.println("PASS N4PlatformTest "+checks+" assertions; production coordinator/notifier/HTTP, recording Android and history substitute");
    }
}
