package org.lsposed.hiddenapibypass;
public class HiddenApiBypass {public static int rule=0;public static boolean chain=false,failDeny=false,missingChain=false;public static java.util.List<String> events=new java.util.ArrayList<>();
 public static Object invoke(Class<?> cl,Object receiver,String name,Object...args)throws Exception {
  events.add(name);
  if(name.equals("asInterface"))return new Object();
  if(name.equals("getUidFirewallRule"))return rule;
  if(name.equals("getFirewallChainEnabled")){if(missingChain)throw new NoSuchMethodException();return chain;}
  if(name.equals("setFirewallChainEnabled")){chain=(Boolean)args[1];return null;}
  if(name.equals("setUidFirewallRule")){if((Integer)args[2]==2&&failDeny)throw new IllegalStateException("fixture failure");rule=(Integer)args[2];return null;}
  throw new NoSuchMethodException(name);
 }
}