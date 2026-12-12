package com.shwan.quotaglass;
import android.app.*;
public class HyperOsEvidenceTest {
 static int checks; static void ok(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 public static void main(String[]a)throws Exception {
  java.security.Security.addProvider(new HostSafety.Provider());
  MainActivity c=HyperOsLiveTest.setup(37);PublicationTest.capability(3,true,true);
  Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);
  Notification n=c.manager.active.get(Surfaces.RESULT);
  ok(n.extras.containsKey("miui.focus.param"),"allowed native island must not be masked by standard capability");
  ok(!n.extras.getBoolean("android.requestPromotedOngoing",false),"no hybrid native/standard request");
  c.manager.active.clear();
  String status=new HyperOsAdapter().status(c);
  ok(status.contains("已交给系统"),"last submitted result survives absence of active notifications");
  ok(status.contains("小米焦点通知"),"last actual route is retained");
  Store.p(c).edit().putBoolean("flash",false).apply();
  ok(new HyperOsAdapter().status(c).contains("关闭"),"application switch distinct from system notification permission");
  c=HyperOsLiveTest.setup(37);PublicationTest.capability(3,true,false);c.manager.failNotify=Surfaces.RESULT;
  try{Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);}catch(RuntimeException failure){}
  ok(new HyperOsAdapter().status(c).contains("发布失败"),"notify failure must be retained instead of claimed success");
  System.out.println("PASS HyperOS native routing and persistent evidence "+checks);
 }
}
