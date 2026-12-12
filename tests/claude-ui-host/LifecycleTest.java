package com.shwan.quotaglass;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.view.*;
import android.widget.*;
import android.app.AlertDialog;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
public final class LifecycleTest {
 static int n;
 static void check(boolean b,String name){n++;if(!b)throw new AssertionError(name);}
 static void await(BooleanSupplier done)throws Exception {long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);do{Handler.drain();if(done.getAsBoolean())return;Thread.sleep(5);}while(System.nanoTime()<until);throw new AssertionError("UI callback timeout");}
 static Button button(View v,String text){if(v instanceof Button&&((Button)v).getText().equals(text))return (Button)v;if(v instanceof ViewGroup)for(View child:((ViewGroup)v).children){Button b=button(child,text);if(b!=null)return b;}return null;}
 static String texts(View v){String s=v instanceof TextView?((TextView)v).getText()+"\n":"";if(v instanceof ViewGroup)for(View child:((ViewGroup)v).children)s+=texts(child);return s;}
 static Intent request(){return new Intent().putExtra("request_generation",8L).putExtra("fence_salt",new byte[32]);}
 static ClaudeWebActivity open(Intent intent,Bundle state){ClaudeWebActivity a=new ClaudeWebActivity();a.intent=intent;a.onCreate(state);return a;}
 public static void main(String[]args)throws Exception{
  ClaudeWebActivity a=open(request(),null);
  button(a.content,"刷新额度").performClick();await(()->a.result.hasExtra("observed"));
  check(texts(a.content).contains("42.25%"),"real activity applies a successful reading");
  Bundle saved=new Bundle();a.onSaveInstanceState(saved);a.onDestroy();
  ClaudeWebActivity b=open(request(),saved);
  check(texts(b.content).contains("42.25%")&&texts(b.content).contains("Test Organization"),"rotation preserves value and organization");
  check(b.result.getLongExtra("observed",0)>0&&!b.result.getBooleanExtra("clear_reading",false),"rotation preserves caller result");
  check(!saved.toString().contains("sessionKey="),"saved state has no session cookie");
  // A login reset completed before a later successful query must not erase that result on rotation.
  button(b.content,"登录 Claude").performClick();await(()->button(b.content,"完成登录")!=null);
  button(b.content,"完成登录").performClick();await(()->b.result.hasExtra("observed"));
  Bundle again=new Bundle();b.onSaveInstanceState(again);b.onDestroy();
  ClaudeWebActivity c=open(request(),again);
  check(c.result.hasExtra("observed")&&!c.result.getBooleanExtra("clear_reading",false),"re-login success survives recreation");
  // Refresh in this test activity's own SQLite context before requesting a deletion target.
  Intent before=c.result;button(c.content,"刷新额度").performClick();await(()->c.result!=before&&c.result.hasExtra("observed"));
  AlertDialog.last=null;button(c.content,"清除当前登录记录").performClick();await(()->AlertDialog.last!=null);
  button(c.content,"‹ 返回").performClick();check(!c.finishing,"explicit back cannot bypass pending deletion guard");
  AlertDialog.last.positive.onClick(null,0);
  check(c.result.getBooleanExtra("history_invalidated",false),"confirmed deletion invalidates caller cache before I/O");
  Bundle deletion=new Bundle();c.onSaveInstanceState(deletion);c.onDestroy();
  ClaudeWebActivity d=open(request(),deletion);Handler.drain();
  check(d.result.getBooleanExtra("history_invalidated",false),"deletion cache invalidation survives recreation");
  CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
  Thread writer=new Thread(()->{synchronized(ClaudeMonitor.LOCK){entered.countDown();try{release.await(4,TimeUnit.SECONDS);}catch(Exception e){throw new RuntimeException(e);}}});writer.start();check(entered.await(3,TimeUnit.SECONDS),"I/O blocked for interaction probe");
  long start=System.nanoTime();button(d.content,"登录 Claude").performClick();long millis=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
  release.countDown();writer.join();check(millis<200,"login click does not wait for monitor I/O");await(()->button(d.content,"完成登录")!=null);
  d.onDestroy();
  ClaudeWebTransport.started=new CountDownLatch(1);ClaudeWebTransport.release=new CountDownLatch(1);
  ClaudeWebActivity e=open(request(),null);button(e.content,"刷新额度").performClick();
  await(()->ClaudeWebTransport.started.getCount()==0);
  Bundle pending=new Bundle();e.onSaveInstanceState(pending);e.onDestroy();
  check(pending.getBoolean("query_pending",false),"in-flight query is saved for restart");
  ClaudeWebActivity f=open(request(),pending);ClaudeWebTransport.release.countDown();
  await(()->f.result.hasExtra("observed"));
  check(!e.result.hasExtra("observed")&&texts(f.content).contains("42.25%"),"rotation restarts current query and rejects old activity response");
  System.out.println("PASS Claude activity lifecycle "+n+" assertions (actual Activity with host framework/transport stand-ins)");
 }
}
