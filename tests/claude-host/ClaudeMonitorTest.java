package com.shwan.quotaglass;
import android.content.Context;
import android.webkit.CookieManager;
import com.shwan.quotaglass.core.ClaudeReading;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
public class ClaudeMonitorTest {
 static int n; static void check(boolean b,String s){n++;if(!b)throw new AssertionError(s);}
 static ClaudeReading reading(double used,long reset,long at){return ClaudeReading.create("Org",used,-1,reset,0,at);}
 static void serializedTransition() throws Exception {
  Context c=new Context(); ClaudeMonitor.setEnabled(c,true);
  String key=ClaudeMonitor.cookie(),org="12345678-1234-1234-1234-123456789abc";
  CountDownLatch inside=new CountDownLatch(1), release=new CountDownLatch(1), switched=new CountDownLatch(1);
  AtomicInteger checks=new AtomicInteger(); long generation=ClaudeMonitor.beginForeground();
  Thread old=new Thread(()->{try{ClaudeMonitor.observe(c,key,org,reading(99,0,System.currentTimeMillis()),generation,()->{
    if(checks.incrementAndGet()==5){inside.countDown();try{release.await(3,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();return false;}}
    return true;},false);}catch(Exception e){throw new RuntimeException(e);}});
  old.start(); check(inside.await(3,TimeUnit.SECONDS),"old request reached final commit guard");
  Thread replacement=new Thread(()->{ClaudeMonitor.beginForeground();switched.countDown();}); replacement.start();
  boolean switchedEarly=switched.await(300,TimeUnit.MILLISECONDS);
  int notificationsAtSwitch=c.notifications.sent.size();
  release.countDown(); old.join(4000); replacement.join(4000);
  check(!old.isAlive()&&!replacement.isAlive(),"both requests finish");
  check(!switchedEarly || c.notifications.sent.size()==notificationsAtSwitch,"old query must not publish after newer request begins");
  long current=ClaudeMonitor.epoch();
  check(ClaudeMonitor.beginForeground(()->false)==0&&ClaudeMonitor.epoch()==current,"cancelled worker cannot supersede the current request");
 }
 static void scopedHistoryDeletion() throws Exception {
  Context c=new Context(); String key=ClaudeMonitor.cookie(),org="12345678-1234-1234-1234-123456789abc";
  long now=System.currentTimeMillis();long first=ClaudeMonitor.beginForeground();
  ClaudeMonitor.observe(c,key,org,reading(10,0,now),first,()->true,false);
  String scope=ClaudeMonitor.activeScope(c),other="bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
  ClaudeMonitor.HistoryTarget target=ClaudeMonitor.historyTarget(c,key,org);
  check(target!=null&&scope.equals(target.scope)&&target.epoch==first,"target is bound to session, organization and epoch");
  check(ClaudeMonitor.historyTarget(c,key,"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa")==null,"unselected organization cannot target current scope");
  ClaudeHistoryStore.record(c,other,now,30,0,-1,0);
  long newer=ClaudeMonitor.beginForeground();
  check(!ClaudeMonitor.clearHistoryIf(c,scope,first),"stale confirmation cannot delete current history");
  check(ClaudeHistoryStore.load(c,scope,10).size()==1,"stale confirmation retains history");
  check(!ClaudeMonitor.clearHistoryIf(c,scope,newer,()->false),"cancelled UI cannot delete history");
  CookieManager.getInstance().value="sessionKey=changed-before-confirmation";
  check(!ClaudeMonitor.clearHistoryIf(c,scope,newer),"changed login cannot clear the previously confirmed scope");
  CookieManager.getInstance().value=key;
  check(ClaudeMonitor.clearHistoryIf(c,scope,newer),"current confirmed scope is cleared");
  check(ClaudeMonitor.observe(c,key,org,reading(50,0,now+1),newer,()->true,false)==null,"in-flight pre-clear result cannot recreate deleted history");
  check(ClaudeHistoryStore.load(c,scope,10).isEmpty()&&ClaudeHistoryStore.load(c,other,10).size()==1,"deletion is restricted to confirmed scope");
  check(scope.equals(ClaudeMonitor.activeScope(c)),"history deletion preserves current session");
 }
 static void nonBlockingUiReads() throws Exception {
  Context c=new Context(); ClaudeMonitor.enabled(c); // Initialize preferences before simulating disk I/O.
  CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1),read=new CountDownLatch(1);
  Thread writer=new Thread(()->{synchronized(ClaudeMonitor.LOCK){entered.countDown();try{release.await(3,TimeUnit.SECONDS);}catch(InterruptedException e){throw new RuntimeException(e);}}});
  writer.start();check(entered.await(3,TimeUnit.SECONDS),"writer owns the I/O lock");
  Thread ui=new Thread(()->{ClaudeMonitor.enabled(c);ClaudeMonitor.threshold(c);ClaudeMonitor.scheduleError(c);ClaudeMonitor.activeScope(c);ClaudeMonitor.activeDeadline(c);read.countDown();});
  ui.start();boolean returned=read.await(300,TimeUnit.MILLISECONDS);release.countDown();writer.join(4000);ui.join(4000);
  check(returned,"UI settings and job-stop reads must not wait for history I/O");
 }
 public static void main(String[] args)throws Exception{
  nonBlockingUiReads();
  serializedTransition();
  scopedHistoryDeletion();
  Context c=new Context();String key=ClaudeMonitor.cookie(),org="12345678-1234-1234-1234-123456789abc";long now=System.currentTimeMillis(),reset=now+3600000;
  check(!ClaudeMonitor.enabled(c),"notifications default off");
  long first=ClaudeMonitor.beginForeground();
  ClaudeMonitor.Receipt a=ClaudeMonitor.observe(c,key,org,reading(100,reset,now),first,()->true,false);
  check(a!=null&&a.samples.size()==1&&a.deadline==reset,"exhaustion stored and real reset used");
  check(c.notifications.sent.isEmpty()&&c.jobs.last==null,"disabled reminder has no background work or notification");
  c.jobs.reject=true;ClaudeMonitor.setEnabled(c,true);check(ClaudeMonitor.scheduleError(c),"schedule rejection is visible");
  c.jobs.reject=false;ClaudeMonitor.setEnabled(c,true);check(!ClaudeMonitor.scheduleError(c),"successful reschedule clears failure");
  check(c.jobs.last!=null&&c.notifications.current.containsKey(664),"enable schedules and shows countdown");
  long second=ClaudeMonitor.beginForeground();ClaudeMonitor.observe(c,key,org,reading(100,reset,now+1),second,()->true,false);
  long alerts=c.notifications.sent.stream().filter(x->x.title.contains("剩余额度较低")).count();
  long third=ClaudeMonitor.beginForeground();ClaudeMonitor.observe(c,key,org,reading(100,reset,now+2),third,()->true,false);
  check(alerts==1&&c.notifications.sent.stream().filter(x->x.title.contains("剩余额度较低")).count()==1,"repeated zero does not repeat low alert");
  long old=ClaudeMonitor.beginForeground();long fresh=ClaudeMonitor.beginForeground();
  check(ClaudeMonitor.observe(c,key,org,reading(0,reset,now+3),old,()->true,false)==null,"older response cannot commit");
  ClaudeMonitor.Receipt done=ClaudeMonitor.observe(c,key,org,reading(70,0,now+4),fresh,()->true,false);
  check(done!=null&&done.samples.size()==4&&c.notifications.sent.stream().anyMatch(x->x.title.contains("额度已恢复")),"actual positive recovery notified and stale result excluded");
  check(c.jobs.last==null&&!c.notifications.current.containsKey(664),"recovery cancels countdown and job");
  long stale=ClaudeMonitor.beginForeground();ClaudeMonitor.invalidate(c);
  check(ClaudeMonitor.observe(c,key,org,reading(100,reset,now+5),stale,()->true,false)==null&&ClaudeMonitor.activeScope(c).isEmpty(),"session invalidation fences late result");
  long next=ClaudeMonitor.beginForeground();ClaudeMonitor.observe(c,key,org,reading(100,0,now+6),next,()->true,false);
  check(c.jobs.last==null&&!c.notifications.current.containsKey(664),"unknown reset creates no countdown or job");
  String scope=ClaudeMonitor.activeScope(c);ClaudeMonitor.failed(c,scope,false);ClaudeMonitor.failed(c,scope,false);
  check(c.notifications.sent.stream().filter(x->x.title.contains("查询失败")).count()==1,"query failure alerted once");
  CookieManager.getInstance().value="sessionKey=different";
  check(ClaudeMonitor.observe(c,key,org,reading(0,0,now+7),ClaudeMonitor.beginForeground(),()->true,false)==null,"changed session cannot commit");
  ClaudeMonitor.setEnabled(c,false);check(c.jobs.last==null&&c.notifications.current.isEmpty(),"disable cancels pending reminders");
  System.out.println("PASS Claude monitor integration "+n+" assertions (host Android stubs)");
 }
}
