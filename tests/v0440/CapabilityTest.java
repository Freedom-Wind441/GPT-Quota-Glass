package com.shwan.quotaglass;
import java.lang.reflect.*;
public class CapabilityTest {
 static int checks; static void ok(boolean b,String reason){checks++;if(!b)throw new AssertionError(reason);}
 static void expire()throws Exception{Field f=HyperOsCapabilities.class.getDeclaredField("checkedAt");f.setAccessible(true);f.setLong(null,0);}
 static void waitProbe()throws Exception{
  Field f=HyperOsCapabilities.class.getDeclaredField("running");f.setAccessible(true);long until=System.nanoTime()+2000000000L;
  while((Boolean)f.get(null)&&System.nanoTime()<until)Thread.yield();
  ok(!(Boolean)f.get(null),"fixture probe completes");
 }
 public static void main(String[] args)throws Exception{
  MainActivity c=new MainActivity();
  for(Boolean permission:new Boolean[]{true,false,null}){
   android.content.ContentResolver.allowed=permission;expire();
   long start=System.nanoTime();HyperOsCapabilities.State initial=HyperOsCapabilities.current(c);
   ok(System.nanoTime()-start<200000000L,"foreground caller does not wait for provider");
   ok(!initial.focus(),"expired/initial permission does not authorize");waitProbe();
   HyperOsCapabilities.State s=HyperOsCapabilities.current(c);
   ok(s.permission==permission,"unknown is distinct from explicit deny");
   ok(s.focus()==Boolean.TRUE.equals(permission),"only explicit permission enables focus");
   ok(s.island()==Boolean.TRUE.equals(permission),"known OS3 property gates island");
  }
  android.provider.Settings.System.protocol=4;android.content.ContentResolver.allowed=true;expire();HyperOsCapabilities.current(c);waitProbe();
  ok(!HyperOsCapabilities.current(c).focus(),"unrecognized future protocol stays standard");
  System.out.println("PASS actual HyperOS background probe "+checks+"; provider/getprop recording fixtures only");
 }
}
