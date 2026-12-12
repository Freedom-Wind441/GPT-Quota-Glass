package com.shwan.quotaglass;
import org.lsposed.hiddenapibypass.HiddenApiBypass;
public class ShizukuBackendTest {
 static int checks;static void ok(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 public static void main(String[]a)throws Exception {
  android.content.Context c=new android.content.Context();
  HyperOsShizuku.Backend port=new HyperOsShizuku.Backend(c);
  HiddenApiBypass.rule=1;HiddenApiBypass.chain=false;
  ok(port.block(),"authorized block with readback");ok(HiddenApiBypass.rule==2&&HiddenApiBypass.chain,"chain9 deny armed");
  ok(port.restore(),"restore succeeds");ok(HiddenApiBypass.rule==1&&!HiddenApiBypass.chain,"original rule and known chain restored");
  HiddenApiBypass.failDeny=true;
  try{port.block();}catch(Exception expected){}
  ok(port.restore(),"partial arm cleanup");ok(HiddenApiBypass.rule==1&&!HiddenApiBypass.chain,"partial arm original state");
  HiddenApiBypass.failDeny=false;ok(port.block(),"next window");
  rikka.shizuku.Shizuku.allowed=false;
  ok(!new HyperOsShizuku.Backend(c).restore(),"lost grant preserves pending restore");
  ok(c.getSharedPreferences("quota_xmsf_recovery",0).getBoolean("pending",false),"pending restore survives backend replacement");
  rikka.shizuku.Shizuku.allowed=true;ok(new HyperOsShizuku.Backend(c).restore(),"reauthorization recovers");
  HiddenApiBypass.rule=2;ok(!port.block(),"preexisting deny not overwritten");ok(HiddenApiBypass.rule==2,"preexisting rule preserved");
  HiddenApiBypass.rule=0;HiddenApiBypass.chain=false;HiddenApiBypass.missingChain=true;
  ok(port.block(),"same upstream route without optional chain getter");ok(port.restore(),"UID restores with absent optional getter");ok(HiddenApiBypass.rule==0&&HiddenApiBypass.chain,"reference leaves chain enabled when original state unknown");
  HiddenApiBypass.missingChain=false;HiddenApiBypass.chain=false;HiddenApiBypass.rule=0;
  java.security.Security.addProvider(new HostSafety.Provider());
  MainActivity app=HyperOsLiveTest.setup(37);Store.p(app).edit().putBoolean("flash",true).apply();
  android.app.Notification focus=new android.app.Notification();focus.extras.putString("miui.focus.param","{}");
  focus.extras.putLong(HyperOsAdapter.UNTIL,android.os.SystemClock.elapsedRealtime()+8000);
  ok(HyperOsShizuku.submit(app,Surfaces.RESULT,focus,QuotaRevision.capture(app)),"authorized publication queues window");
  long end=System.nanoTime()+3000000000L;
  while(!app.manager.active.containsKey(Surfaces.RESULT)&&System.nanoTime()<end)Thread.yield();
  while(HiddenApiBypass.rule==2&&System.nanoTime()<end)Thread.yield();
  ok(app.manager.active.containsKey(Surfaces.RESULT),"worker posts notification");
  ok(HiddenApiBypass.rule==0&&!HiddenApiBypass.chain,"worker restores after publication");
  long begin=System.nanoTime();QuotaRevision revision=QuotaRevision.capture(app);
  revision.runIfCurrent(()->HyperOsShizuku.submit(app,Surfaces.RESULT,focus,revision));
  ok(System.nanoTime()-begin<500000000L,"submit must not wait while holding account publication lock");
  HyperOsShizuku.awaitPending();
  ok(HiddenApiBypass.rule==0&&!HiddenApiBypass.chain,"job barrier finishes only after restoration");
  app.manager.active.clear();Store.p(app).edit().putBoolean("flash",false).apply();HiddenApiBypass.events.clear();
  HyperOsShizuku.submit(app,Surfaces.RESULT,focus,QuotaRevision.capture(app));HyperOsShizuku.awaitPending();
  ok(app.manager.active.isEmpty()&&HiddenApiBypass.events.isEmpty(),"disabled switch does not arm or republish queued work");
  System.out.println("PASS actual Shizuku backend "+checks+"; fake Binder/permission service, no OEM execution");
 }
}