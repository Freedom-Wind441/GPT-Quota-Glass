package com.shwan.quotaglass;
import android.app.job.JobParameters;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import com.shwan.quotaglass.core.ClaudeReading;
public class ClaudeResetJobTest {
 static final String ORG="12345678-1234-1234-1234-123456789abc";
 static void check(boolean value,String why){if(!value)throw new AssertionError(why);}
 static ClaudeResetJob start()throws Exception{
  ClaudeWebTransport.started=new CountDownLatch(1);ClaudeWebTransport.release=new CountDownLatch(1);
  ClaudeResetJob service=new ClaudeResetJob();service.onCreate();ClaudeMonitor.setEnabled(service,true);
  long now=System.currentTimeMillis();String key=ClaudeMonitor.cookie();
  ClaudeReading empty=ClaudeReading.create("Org",100,-1,now-1000,0,now);
  ClaudeMonitor.observe(service,key,ORG,empty,ClaudeMonitor.beginForeground(),()->true,false);
  check(service.jobs.last!=null,"baseline scheduled");service.jobs.last=null;
  service.onStartJob(new JobParameters());
  check(ClaudeWebTransport.started.await(3,TimeUnit.SECONDS),"background query started");
  return service;
 }
 static void finish(ClaudeResetJob service)throws Exception{
  ClaudeWebTransport.release.countDown();long until=System.currentTimeMillis()+3000;
  while(service.finished==0&&System.currentTimeMillis()<until)Thread.sleep(5);
  check(service.finished>0,"background job finished");Thread.sleep(100);
 }
 public static void main(String[] args)throws Exception{
  ClaudeResetJob service=start();ClaudeMonitor.beginForeground();finish(service);
  check(service.jobs.last!=null,"superseded background query must preserve pending recheck");
  check(service.jobs.last.delay>=14*60000L,"overdue retry is delayed to avoid a tight loop");
  service=start();ClaudeMonitor.beginForeground();ClaudeMonitor.setEnabled(service,false);finish(service);
  check(service.jobs.last==null,"disabled reminders must not be rearmed");
  service=start();ClaudeMonitor.invalidate(service);finish(service);
  check(service.jobs.last==null,"invalidated account must not be rearmed");
  service=start();long epoch=ClaudeMonitor.beginForeground();long now=System.currentTimeMillis()+2;
  ClaudeMonitor.observe(service,ClaudeMonitor.cookie(),ORG,ClaudeReading.create("Org",70,-1,0,0,now),epoch,()->true,false);
  finish(service);check(service.jobs.last==null,"real recovery cancels old background work");
  
  service=new ClaudeResetJob();service.onCreate();ClaudeMonitor.setEnabled(service,true);now=System.currentTimeMillis();
  ClaudeMonitor.observe(service,ClaudeMonitor.cookie(),ORG,ClaudeReading.create("Org",100,-1,now+30000,0,now),ClaudeMonitor.beginForeground(),()->true,false);
  service.jobs.last=null;ClaudeOrgVault.fail=true;service.onStartJob(new JobParameters());
  long until=System.currentTimeMillis()+3000;while(service.finished==0&&System.currentTimeMillis()<until)Thread.sleep(5);
  check(service.finished>0,"job finished after vault failure");
  check(service.notifications.sent.stream().anyMatch(x->x.title.contains("查询失败")),"credential decryption failure is reported");
  check(!service.retry,"credential decryption failure does not retry forever");ClaudeOrgVault.fail=false;
  System.out.println("PASS superseded reset job, retry delay, disable, invalidation, recovery and credential failure");
 }
}
