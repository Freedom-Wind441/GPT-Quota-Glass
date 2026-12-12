package com.shwan.quotaglass;
import java.util.*;import java.lang.reflect.*;import android.app.*;
public class HyperOsLiveTest {
 static int checks;static void ok(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static MainActivity setup(int api)throws Exception {
  android.os.Build.VERSION.SDK_INT=api;
  Map<String,String> p=new HashMap<>();p.put("ro.mi.os.version.name","OS4");
  DeviceCapabilities.override=DeviceProfile.resolve("Xiaomi","Xiaomi","HOST","BUILD",api,p);
  MainActivity c=new MainActivity();ArchitectureRegression.setup(c);Store.p(c).edit().putBoolean("flash",true).apply();return c;
 }
 static void expire()throws Exception {Field f=HyperOsCapabilities.class.getDeclaredField("checkedAt");f.setAccessible(true);f.setLong(null,0);}
 static void waitProbe()throws Exception {Field f=HyperOsCapabilities.class.getDeclaredField("running");f.setAccessible(true);long end=System.nanoTime()+2000000000L;while((Boolean)f.get(null)&&System.nanoTime()<end)Thread.yield();ok(!(Boolean)f.get(null),"probe finished");}
 public static void main(String[]a)throws Exception {
  java.security.Security.addProvider(new HostSafety.Provider());
  MainActivity c=setup(36);PublicationTest.capability(3,true,false);
  Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);
  Notification n=c.manager.active.get(Surfaces.RESULT);
  ok(n.extras.getBoolean("android.requestPromotedOngoing",false),"focus denial must not block standard live request");
  ok(n.ongoing,"live request is ongoing");ok(n.chip!=null,"live request has chip");
  ok(!n.extras.containsKey("miui.focus.param"),"standard path carries no Xiaomi focus JSON");
  ok(!c.manager.active.containsKey(Surfaces.LIVE),"single result identity");
  Store.p(c).edit().putBoolean("flash",false).apply();SystemSurfaces.refresh(c);
  ok(c.manager.active.containsKey(Surfaces.RESULT),"closing live preserves ordinary result");
  ok(!c.manager.active.get(Surfaces.RESULT).ongoing,"closing demotes ongoing");
  // Expiry demotes instead of removing the result, and a stale timer cannot alter a new revision.
  c=setup(36);PublicationTest.capability(3,true,false);
  Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);
  android.os.SystemClock.now+=7900;Runnable timer;
  while((timer=android.os.Handler.delayed.poll())!=null)timer.run();
  ok(c.manager.active.containsKey(Surfaces.RESULT),"expiry preserves result");
  ok(!c.manager.active.get(Surfaces.RESULT).extras.getBoolean("android.requestPromotedOngoing",false),"expiry removes promotion request");
  c.manager.promotionAllowed=false;Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);
  ok(!c.manager.active.get(Surfaces.RESULT).ongoing,"both permissions denied stays ordinary");
  c.manager.promotionAllowed=true;Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);
  QuotaRevision old=QuotaRevision.capture(c);Vault.clear(c);
  Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);
  Notification latest=c.manager.active.get(Surfaces.RESULT);new HyperOsAdapter().end(c,old);
  ok(latest==c.manager.active.get(Surfaces.RESULT),"old account cannot end new result");
  while((timer=android.os.Handler.delayed.poll())!=null)timer.run();
  c=setup(35);android.content.ContentResolver.allowed=true;expire();
  synchronized(HyperOsCapabilities.class){Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);}
  waitProbe();long deadline=System.nanoTime()+2000000000L;
  while(!c.manager.active.get(Surfaces.RESULT).extras.containsKey("miui.focus.param") && System.nanoTime()<deadline){android.os.Handler.drain();Thread.yield();}

  ok(c.manager.active.get(Surfaces.RESULT).extras.containsKey("miui.focus.param"),"cold probe upgrades existing result on older Android");
  System.out.println("PASS new HyperOS live paths "+checks);
 }
}
