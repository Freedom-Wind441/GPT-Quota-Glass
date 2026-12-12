package com.shwan.quotaglass;
import java.util.*;import org.json.*;
public class HyperOsTest {
 static int checks;static void ok(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 public static void main(String[] args)throws Exception{
  Map<String,String> props=new HashMap<>();props.put("ro.mi.os.version.name","OS3.0");
  DeviceProfile d=DeviceProfile.resolve("Xiaomi","Xiaomi","test","BUILD",36,props);
  SystemSurfaceAdapter adapter=SystemSurfaces.resolve(d);
  ok(adapter!=null,"HyperOS must have a registered adapter");
  ok(!adapter.supports(DeviceProfile.resolve("Xiaomi","Xiaomi","test","BUILD",36,new HashMap<>())),"brand alone cannot enable HyperOS");
  if(args.length>0&&args[0].equals("catalogue")){System.out.println("PASS catalogue "+checks);return;}
  Class<?> payload=Class.forName("com.shwan.quotaglass.HyperOsPayload");
  java.lang.reflect.Method build=payload.getDeclaredMethod("build",int.class,boolean.class,String.class,String.class,String.class);build.setAccessible(true);
  JSONObject p=new JSONObject((String)build.invoke(null,3,true,"5H 25%","Week 80%","25%" )).getJSONObject("param_v2");
  ok(p.getJSONObject("param_island").getInt("islandTimeout") > 8,"formal island must remain beyond eight seconds");
  ok(p.getString("business").equals("quota_status"),"no fake travel/media scene");
  ok(!p.getBoolean("filterWhenNoPermission"),"plain notification fallback preserved");
  ok(p.getJSONObject("baseInfo").getString("content").equals("Week 80%"),"expanded quota content");
  ok(p.getJSONObject("param_island").getJSONObject("bigIslandArea").getJSONObject("imageTextInfoLeft").getJSONObject("textInfo").getString("title").equals("25%"),"compact real value");
  java.lang.reflect.Method detailed=payload.getDeclaredMethod("build",int.class,boolean.class,String.class,String.class,String.class,int.class,String.class,String.class,boolean.class); detailed.setAccessible(true);
  JSONObject detailedBody=new JSONObject((String)detailed.invoke(null,3,true,"5H 25%","剩余额度","25%",25,"重置 20:00","本周 80%",false)).getJSONObject("param_v2");
  ok(detailedBody.getJSONObject("progressInfo").getInt("progress")==25,"expanded progress reflects quota");
  ok(detailedBody.getJSONObject("param_island").getJSONObject("bigIslandArea").getJSONObject("progressTextInfo").getJSONObject("progressInfo").getInt("progress")==25,"summary displays quota progress");
  java.lang.reflect.Method themed=payload.getDeclaredMethod("build",int.class,boolean.class,String.class,String.class,String.class,int.class,String.class,String.class,boolean.class,int.class); themed.setAccessible(true);
  for (int seed : new int[]{0xff007aff, 0xffc64380, 0xff004321}) {
   JSONObject body=new JSONObject((String)themed.invoke(null,3,true,"Q","C","25%",25,"","",false,seed)).getJSONObject("param_v2");
   String expected=String.format(Locale.ROOT,"#%06X",seed & 0xffffff);
   ok(body.getJSONObject("progressInfo").getString("colorProgress").equals(expected),"expanded theme color");
   ok(body.getJSONObject("progressInfo").getString("colorProgressEnd").equals(expected),"expanded end color");
   ok(body.getJSONObject("param_island").getJSONObject("bigIslandArea").getJSONObject("progressTextInfo").getJSONObject("progressInfo").getString("colorReach").equals(expected),"island theme color");
  }
  JSONObject os2=new JSONObject((String)build.invoke(null,2,true,"Q","C","—")).getJSONObject("param_v2");
  ok(!os2.has("param_island"),"OS2 cannot emit OS3 island template");
  for(int protocol:new int[]{0,1,4,99})ok(build.invoke(null,protocol,true,"Q","C","—")==null,"unknown/unsupported protocol returns standard fallback");
  System.out.println("PASS HyperOS payload/catalogue "+checks);
 }
}
