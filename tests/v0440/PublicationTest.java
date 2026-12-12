package com.shwan.quotaglass;
import java.util.*;import org.json.*;import android.app.*;import java.lang.reflect.*;
public class PublicationTest {
 static int checks;static void ok(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 static void capability(int protocol,Boolean island,Boolean permission)throws Exception{
  Class<?> type=Class.forName("com.shwan.quotaglass.HyperOsCapabilities$State");Constructor<?> ctor=type.getDeclaredConstructors()[0];ctor.setAccessible(true);
  Class<?> caps=Class.forName("com.shwan.quotaglass.HyperOsCapabilities");
  Field state=caps.getDeclaredField("state");state.setAccessible(true);state.set(null,ctor.newInstance(protocol,island,permission));
  Field at=caps.getDeclaredField("checkedAt");at.setAccessible(true);at.setLong(null,android.os.SystemClock.elapsedRealtime());
 }
 public static void main(String[] a)throws Exception{
  android.os.Build.VERSION.SDK_INT=35;java.security.Security.addProvider(new HostSafety.Provider());
  Map<String,String> props=new HashMap<>();props.put("ro.mi.os.version.name","OS3");
  DeviceCapabilities.override=DeviceProfile.resolve("Xiaomi","Xiaomi","HOST","BUILD",36,props);
  MainActivity c=new MainActivity();ArchitectureRegression.setup(c);Store.p(c).edit().putBoolean("flash",true).apply();
  for(int protocol:new int[]{0,1,2,3,4})for(Boolean permission:new Boolean[]{null,false,true}){
   capability(protocol,true,permission);c.manager.active.clear();
   Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);
   ok(c.manager.active.containsKey(Surfaces.RESULT),"standard fallback always posted");
   ok(!c.manager.active.containsKey(Surfaces.LIVE),"single result cannot duplicate LIVE");
   Notification n=c.manager.active.get(Surfaces.RESULT);
   boolean promoted=(protocol==2||protocol==3)&&Boolean.TRUE.equals(permission);
   ok(n.extras.containsKey("miui.focus.param")==promoted,"permission/protocol gate");
   if(promoted){JSONObject p=new JSONObject(n.extras.getString("miui.focus.param")).getJSONObject("param_v2");ok(p.has("param_island")== (protocol==3),"OS2 focus versus OS3 island");}
   ok(Store.p(c).getBoolean("flash",false),"fallback preserves preference");
  }
  capability(3,false,true);Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);
  ok(!new JSONObject(c.manager.active.get(Surfaces.RESULT).extras.getString("miui.focus.param")).getJSONObject("param_v2").has("param_island"),"no island without device feature");
  capability(3,true,true);Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);
  capability(3,true,false);SystemSurfaces.refresh(c);
  ok(c.manager.active.containsKey(Surfaces.RESULT),"revocation keeps ordinary result");
  ok(!c.manager.active.get(Surfaces.RESULT).extras.containsKey("miui.focus.param"),"revocation strips OEM payload");
  capability(3,true,true);Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);
  Store.p(c).edit().putBoolean("flash",false).apply();SystemSurfaces.refresh(c);
  ok(c.manager.active.containsKey(Surfaces.RESULT) && !c.manager.active.get(Surfaces.RESULT).extras.containsKey("miui.focus.param"),"turning off demotes owned OEM result");
  Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);SystemSurfaces.refresh(c);
  ok(c.manager.active.containsKey(Surfaces.RESULT),"ordinary result survives OEM disabled cleanup");
  Store.p(c).edit().putBoolean("flash",true).apply();capability(3,true,true);
  QuotaRevision old=QuotaRevision.capture(c);Vault.clear(c);
  Surfaces.queryResult(c,com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE);
  Notification latest=c.manager.active.get(Surfaces.RESULT);new HyperOsAdapter().end(c,old);
  ok(c.manager.active.get(Surfaces.RESULT)==latest,"late old end cannot cancel current account");
  new HyperOsAdapter().show(c,old,null);ok(!c.manager.active.containsKey(Surfaces.LIVE),"old account cannot publish preview");
  System.out.println("PASS HyperOS real publishers "+checks+"; explicit Android fixtures, no OEM device");
 }
}
