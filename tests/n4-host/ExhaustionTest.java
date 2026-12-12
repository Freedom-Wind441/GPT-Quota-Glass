package com.shwan.quotaglass;
import com.shwan.quotaglass.core.*;
public class ExhaustionTest {
 static int checks;
 static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
 public static void main(String[] args)throws Exception{
  java.security.Security.addProvider(new HostSafety.Provider());
  MainActivity c=new MainActivity();N4PlatformTest.setup(c);
  Store.p(c).edit().putBoolean(MonitorRuntime.PERIODIC,true).putInt(MonitorRuntime.PERIODIC_INTERVAL,5).apply();
  long now=MonitorRuntime.now(),reset=now+18000000L;
  com.shwan.quotaglass.repository.QuotaRepository.Receipt zero=N4PlatformTest.accepted(c,0,.8,reset);
  check(c.manager.active.get(85).chrono && c.manager.active.get(85).countDown
    && c.manager.active.get(85).when==reset,"countdown uses exact server deadline in native notification");
  int before=c.manager.posts;QueryClient.feedback(c,zero);
  check(c.manager.posts==before,"current zero feedback cannot republish a result");
  long wall=System.currentTimeMillis();
  check(Math.abs(MonitorRuntime.nextDeadline(c,wall+300000L)-(wall+18000000L))<2000,"zero waits until server reset, ignoring regular and report intervals");
  N4PlatformTest.tick(5);
  check(!MonitorRuntime.reportQueryDue(c),"zero does not trigger periodic queries");
  int posts=c.manager.posts;
  N4PlatformTest.accepted(c,0,.8,reset);
  check(c.manager.posts==posts,"unchanged zero does not republish alerts or countdown");
  ConsumptionMonitor.State restored=MonitorRuntime.load(c);MonitorRuntime.save(c,restored);
  check(!MonitorRuntime.reportQueryDue(c),"wait survives durable state round trip");
  N4PlatformTest.tick(295);
  check(!c.manager.active.containsKey(86),"timer alone never claims recovery");
  N4PlatformTest.accepted(c,0,.8,reset);
  check(!c.manager.active.containsKey(86),"zero at deadline never claims recovery");
  long next=MonitorRuntime.nextDeadline(c,System.currentTimeMillis()+300000L);
  check(next>=System.currentTimeMillis()+299000L,"late zero uses bounded retry rather than an alarm loop");
  N4PlatformTest.tick(5);N4PlatformTest.accepted(c,1,.8,reset+18000000L);
  check(c.manager.active.containsKey(86),"fresh positive after zero publishes recovery");
  posts=c.manager.posts;N4PlatformTest.tick(1);N4PlatformTest.accepted(c,1,.8,reset+18000000L);
  check(c.manager.posts==posts,"recovery is delivered once");
  check(!c.manager.active.containsKey(85),"countdown removed after recovery");
  N4PlatformTest.setup(c);Store.p(c).edit().putBoolean(MonitorRuntime.ENABLED,false).apply();
  reset=MonitorRuntime.now()+18000000L;N4PlatformTest.accepted(c,0,0,reset);
  N4PlatformTest.tick(5);N4PlatformTest.accepted(c,1,0,reset+18000000L);
  check(c.manager.active.get(86).text.contains("5H")&&!c.manager.active.get(86).text.contains("本周"),"partial recovery names only recovered scope with adaptive disabled");
  check(c.manager.active.containsKey(85),"other exhausted scope keeps countdown");
  Store.p(c).edit().putBoolean("poll",false).apply();
  N4PlatformTest.tick(1);N4PlatformTest.accepted(c,1,0,reset+18000000L);
  check(!c.manager.active.containsKey(85),"turning automatic queries off removes the waiting card");
  N4PlatformTest.setup(c);reset=MonitorRuntime.now()+18000000L;N4PlatformTest.accepted(c,0,.8,reset);
  c.manager.active.clear();QuotaRecovery.waitIdentity="";QuotaRecovery.sync(c);
  check(c.manager.active.containsKey(85) && c.manager.active.get(85).once,"process restart recreates silent countdown from durable state");
  c.manager.enabled=false;N4PlatformTest.tick(5);N4PlatformTest.accepted(c,1,.8,reset+18000000L);
  check(MonitorRuntime.load(c).exhausted.get(N4PlatformTest.A).recovered,"disabled channel retains undelivered recovery");
  c.manager.enabled=true;N4PlatformTest.tick(5);N4PlatformTest.accepted(c,1,.8,reset+18000000L);
  check(c.manager.active.containsKey(86)&&MonitorRuntime.load(c).exhausted.isEmpty(),"fresh retry delivers recovery after permission restoration");
  N4PlatformTest.setup(c);reset=MonitorRuntime.now()+18000000L;N4PlatformTest.accepted(c,0,.8,reset);
  MonitorRuntime.anchorWall-=3600000L;
  check(ExhaustionWait.waiting(MonitorRuntime.load(c)),"process clock rollback retains exhaustion state");
  N4PlatformTest.setup(c);reset=MonitorRuntime.now()+18000000L;N4PlatformTest.accepted(c,0,.8,reset);
  N4PlatformTest.tick(5);
  com.shwan.quotaglass.repository.QuotaRepository.Receipt failed=new AndroidQuotaCache(c).commit(QueryState.generation(c),null,QuotaSnapshot.Error.NETWORK,MonitorRuntime.now());
  MonitorRuntime.completed(c,failed);
  check(!c.manager.active.containsKey(86)&&ExhaustionWait.waiting(MonitorRuntime.load(c)),"network failure preserves wait without claiming recovery");
  N4PlatformTest.setup(c);reset=MonitorRuntime.now()+18000000L;N4PlatformTest.accepted(c,0,.8,reset);
  posts=c.manager.posts;N4PlatformTest.tick(5);N4PlatformTest.accepted(c,.00001,.8,reset+18000000L);
  check(c.manager.posts==posts+1,"low positive recovery produces one notification without duplicate low-quota alert");
  check(!c.manager.active.get(86).text.contains("剩余 0%"),"a small positive recovery is never formatted as zero");
  System.out.println("PASS exhaustion platform "+checks+" assertions");
 }
}
