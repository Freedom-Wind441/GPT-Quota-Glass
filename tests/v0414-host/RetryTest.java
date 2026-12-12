package com.shwan.quotaglass;
import java.net.*;import java.io.*;import java.security.*;import java.util.*;import java.util.concurrent.*;
import android.os.SystemClock;
import com.shwan.quotaglass.core.*;import com.shwan.quotaglass.repository.*;import org.json.*;
/** Actual query/admission/diagnostic classes; network/framework are explicit recording substitutes. */
public final class RetryTest {
 static int checks,mode;static List<String> paths=new ArrayList<>();static CountDownLatch entered,release;
 static void check(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 static class Connection extends SafetyRegression.Connection {
  Connection(URL u){super(u);}
  public void connect(){if(mode==1)RetryTest.<RuntimeException>fail(new SocketTimeoutException("synthetic connect timeout"));}
  public int getResponseCode()throws IOException{
   paths.add(url.getPath());
   if(entered!=null){entered.countDown();try{if(!release.await(3,TimeUnit.SECONDS))throw new IOException("fixture gate");}catch(InterruptedException e){throw new IOException(e);}}
   if(mode==2)throw new SocketTimeoutException("synthetic response timeout");
   if(mode==3)throw new UnknownHostException("synthetic DNS failure");
   if(mode==4)return 429;if(mode==5)return 503;if(mode==6)return 401;
   if(mode==7&&url.getPath().contains("/wham/"))return 404;
   return 200;
  }
  public String getHeaderField(String n){return mode==5&&"Retry-After".equals(n)?"120":null;}
  public InputStream getInputStream(){
   if(mode==8)return new InputStream(){public int read()throws IOException{throw new SocketTimeoutException("synthetic body timeout");}};
   return super.getInputStream();
  }
 }
 @SuppressWarnings("unchecked") static <E extends Throwable> void fail(Throwable e)throws E{throw (E)e;}
 static void setup(MainActivity c)throws Exception{N4PlatformTest.setup(c);paths.clear();mode=0;entered=release=null;}
 static JSONObject http(MainActivity c)throws Exception{
  JSONArray events=MonitorDiagnostics.sanitized(c).getJSONArray("events");
  for(int i=events.length()-1;i>=0;i--){JSONObject v=events.getJSONObject(i);if("HTTP_ATTEMPT".equals(v.getString("event")))return v;}
  throw new AssertionError("missing HTTP evidence");
 }
 static void legacy(MainActivity c,QuotaSnapshot.Error error)throws Exception{
  new AndroidQuotaCache(c).commit(QueryState.generation(c),null,error,MonitorRuntime.now());
  ConsumptionMonitor.State s=MonitorRuntime.load(c);s.retryAt=MonitorRuntime.now()+300000;s.retryError=error;MonitorRuntime.save(c,s);
  JSONObject j=new JSONObject(Store.p(c).getString(MonitorRuntime.STATE,"{}"));j.remove("retry_error");j.remove("hard_retry");j.remove("manual_retry");Store.p(c).edit().putString(MonitorRuntime.STATE,j.toString()).apply();
 }
 public static void main(String[]args)throws Exception{
  Security.addProvider(new HostSafety.Provider());URL.setURLStreamHandlerFactory(p->"https".equals(p)?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Connection(u);}}:null);
  MainActivity c=new MainActivity();setup(c);mode=2;check(QueryClient.query(c,false).snapshot.error==QuotaSnapshot.Error.TIMEOUT,"response timeout classified");
  check(http(c).getString("phase").equals("RESPONSE")&&http(c).getInt("http_status")==0,"timeout records response phase without fake status");
  check(MonitorRuntime.blockedUntil(c)-MonitorRuntime.now()==300000,"background timeout retains five-minute backoff");
  mode=0;int count=paths.size();check(QueryClient.query(c,false)==null&&paths.size()==count,"background still waits after network recovers");
  check(QueryClient.queryManual(c,false).snapshot.error==QuotaSnapshot.Error.NONE&&paths.size()==count+1,"explicit manual request immediately recovers during soft backoff");
  check(paths.get(paths.size()-1).equals("/backend-api/wham/usage"),"official WHAM path is first");
  check(MonitorRuntime.blockedUntil(c)==0,"successful manual request clears background failure wait");
  for(int i=0;i<20;i++)check(QueryClient.queryManual(c,false)==null,"rapid repeated manual request blocked #"+i);
  check(paths.size()==count+1,"rapid taps cannot produce request storm");check(MonitorRuntime.manualWaitMessage(c).contains("10"),"cooldown feedback shows remaining seconds");
  SystemClock.now+=10000;check(QueryClient.queryManual(c,false)!=null,"manual request available after ten seconds");
  setup(c);mode=3;QueryClient.query(c,false);mode=0;check(QueryClient.queryManual(c,false)!=null,"network failure also permits user recovery");
  setup(c);mode=4;QueryClient.query(c,false);count=paths.size();check(QueryClient.queryManual(c,false)==null&&paths.size()==count,"429 cannot be bypassed manually");
  check(MonitorRuntime.manualWaitMessage(c).contains("服务端要求等待"),"429 feedback explains hard wait");
  setup(c);mode=5;QueryClient.query(c,false);count=paths.size();check(QueryClient.queryManual(c,false)==null&&paths.size()==count,"Retry-After cannot be bypassed on server error");
  setup(c);mode=6;QueryClient.query(c,false);count=paths.size();check(QueryClient.queryManual(c,false)==null&&paths.size()==count,"401 requires reconnect, no manual HTTP");
  setup(c);mode=7;check(QueryClient.query(c,false).snapshot.error==QuotaSnapshot.Error.NONE,"404 compatibility fallback succeeds");
  check(paths.equals(Arrays.asList("/backend-api/wham/usage","/backend-api/codex/usage")),"fallback order is bounded and exact");
  check(http(c).getString("endpoint").equals("CODEX")&&http(c).getInt("http_status")==200,"fallback diagnostic captures actual endpoint/status");
  setup(c);mode=8;check(QueryClient.query(c,false).snapshot.error==QuotaSnapshot.Error.TIMEOUT&&http(c).getString("phase").equals("BODY"),"body timeout distinguishable from response timeout");
  setup(c);mode=1;check(QueryClient.query(c,false).snapshot.error==QuotaSnapshot.Error.TIMEOUT&&http(c).getString("phase").equals("CONNECT"),"connection timeout distinguishable from body/response timeout");
  setup(c);legacy(c,QuotaSnapshot.Error.TIMEOUT);check(QueryClient.queryManual(c,false)!=null,"old version soft state recovers without clearing all monitoring state");
  setup(c);legacy(c,QuotaSnapshot.Error.RATE_LIMITED);check(QueryClient.queryManual(c,false)==null&&paths.isEmpty(),"old version rate-limited state remains protected");
  setup(c);legacy(c,QuotaSnapshot.Error.TIMEOUT);JSONObject damaged=new JSONObject(Store.p(c).getString(MonitorRuntime.STATE,"{}"));damaged.put("retry_error","bad-tag");Store.p(c).edit().putString(MonitorRuntime.STATE,damaged.toString()).apply();check(QueryClient.queryManual(c,false)==null&&paths.isEmpty(),"unknown corrupted retry reason is not silently bypassed");
  setup(c);legacy(c,QuotaSnapshot.Error.TIMEOUT);final QuotaRepository.Receipt[] results=new QuotaRepository.Receipt[2];
  Thread background=new Thread(()->results[0]=QueryClient.query(c,false)),manual=new Thread(()->results[1]=QueryClient.queryManual(c,false));
  synchronized(QueryClient.LOCK){background.start();long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);while(background.getState()!=Thread.State.BLOCKED&&System.nanoTime()<until)Thread.yield();check(background.getState()==Thread.State.BLOCKED,"background leader reaches admission lock");manual.start();until=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);while(manual.getState()!=Thread.State.WAITING&&System.nanoTime()<until)Thread.yield();check(manual.getState()==Thread.State.WAITING,"manual joins background leader");}
  background.join(3000);manual.join(3000);check(!background.isAlive()&&!manual.isAlive()&&results[0]==null&&results[1]!=null&&paths.size()==1,"gated background leader cannot swallow manual recovery; one replacement");
  setup(c);entered=new CountDownLatch(1);release=new CountDownLatch(1);Thread first=new Thread(()->results[0]=QueryClient.queryManual(c,false)),second=new Thread(()->results[1]=QueryClient.queryManual(c,false));first.start();check(entered.await(2,TimeUnit.SECONDS),"manual starts actual HTTP fixture");second.start();long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);while(second.getState()!=Thread.State.WAITING&&System.nanoTime()<until)Thread.yield();check(second.getState()==Thread.State.WAITING,"overlapping manual requests share flight");release.countDown();first.join(3000);second.join(3000);check(results[0]==results[1]&&paths.size()==1,"shared manual query uses one HTTP and receipt");entered=release=null;
  JSONObject detail=http(c);detail.put("token","do-not-export").put("url","https://secret");Store.p(c).edit().putString(MonitorDiagnostics.KEY,new JSONObject().put("events",new JSONArray().put(detail)).toString()).apply();check(!MonitorDiagnostics.report(c).contains("do-not-export")&&!MonitorDiagnostics.report(c).contains("https://"),"HTTP metadata whitelist excludes injected credentials and URLs");
  long epoch=QueryState.generation(c);Vault.save(c,"synthetic-different-account-not-real");MonitorDiagnostics.http(c,epoch,MonitorDiagnostics.Endpoint.WHAM,MonitorDiagnostics.Phase.BODY,200,SystemClock.elapsedRealtime(),QuotaSnapshot.Error.TIMEOUT);check(!Store.p(c).contains(MonitorDiagnostics.KEY),"old account HTTP completion cannot restore cleared diagnostics");
  setup(c);legacy(c,QuotaSnapshot.Error.TIMEOUT);UiQueryTask.attach(c);UiQueryTask.start(c);until=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);while(UiQueryTask.running&&System.nanoTime()<until){android.os.Handler.drain();Thread.yield();}android.os.Handler.drain();check(!UiQueryTask.running&&paths.size()==1&&Store.snapshot(c,System.currentTimeMillis()).error==QuotaSnapshot.Error.NONE,"actual UI task uses manual recovery entry");
  ConsumptionMonitor.State clock=MonitorRuntime.load(c);clock.retryAt=MonitorRuntime.now()+300000;clock.hardRetryAt=MonitorRuntime.now()+60000;clock.manualRetryAt=MonitorRuntime.now()+10000;clock.retryError=QuotaSnapshot.Error.TIMEOUT;MonitorRuntime.save(c,clock);JSONObject future=new JSONObject(Store.p(c).getString(MonitorRuntime.STATE,"{}"));long saved=future.getLong("saved");future.put("saved",saved+3600000).put("retry",saved+3900000).put("hard_retry",saved+3660000).put("manual_retry",saved+3610000);Store.p(c).edit().putString(MonitorRuntime.STATE,future.toString()).apply();clock=MonitorRuntime.load(c);check(clock.retryAt==MonitorRuntime.now()+300000&&clock.hardRetryAt==MonitorRuntime.now()+60000&&clock.manualRetryAt==MonitorRuntime.now()+10000,"backwards-clock repair preserves distinct bounded waits");
  System.out.println("PASS V0.41.4 retry "+checks+" assertions; actual query/UI/coordinator, explicit network/framework substitutes; no device claim");
 }
}
