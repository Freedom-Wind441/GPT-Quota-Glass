package com.shwan.quotaglass;
import android.os.Handler;
import android.content.Context;
import com.shwan.quotaglass.core.ActivityUsage.Metric;
import java.nio.file.*;
import java.time.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Actual session + both actual clients/parsers; only identity/HTTP/main-loop are controlled. */
public final class SessionIntegrationTest {
    static int checks;
    static void check(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
    static void await(BooleanSupplier done)throws Exception {
        long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        while(!done.getAsBoolean()&&System.nanoTime()<until){Handler.drain();Thread.yield();}
        Handler.drain();check(done.getAsBoolean(),"bounded async completion");
    }
    public static void main(String[]args)throws Exception {
        Context app=new Context();Store.pref.put("owner","identity-a");Store.pref.put("session","session-a");
        AnalysisSession session=AnalysisSession.get(app);
        String row="{date:'"+LocalDate.now(ZoneOffset.UTC)+"',models:[{model:'integration-fixture',credits:0.001}]}";
        QueryClient.body="{units:'credits',data:["+row+"]}";
        session.loadDaily(Metric.USAGE,7);await(()->session.pending==null);
        check(session.daily(Metric.USAGE,7).data.knownTotal()==.001,"actual session/client/parser end to end");
        Object seven=session.daily(Metric.USAGE,7).data;
        session.loadDaily(Metric.USAGE,30);await(()->session.pending==null);
        check(session.daily(Metric.USAGE,30).data.days.size()==30&&session.daily(Metric.USAGE,7).data==seven,"actual ranges remain independent");
        QueryClient.status=503;session.loadDaily(Metric.USAGE,7);await(()->session.pending==null);
        check(session.daily(Metric.USAGE,7).data==seven,"real client network classification retains result");QueryClient.status=0;
        QueryClient.entered=new CountDownLatch(1);QueryClient.release=new CountDownLatch(1);
        session.loadDaily(Metric.USAGE,7);check(QueryClient.entered.await(3,TimeUnit.SECONDS),"HTTP reached controlled gate");
        Store.pref.put("owner","identity-b");QueryState.epoch++;Handler.drain();
        QueryClient.release.countDown();await(()->!ActivityUsageClientTestBusy.busy());
        check(session.daily(Metric.USAGE,7).data==null&&session.pending==null,"old actual-client result rejected after account change");
        QueryClient.entered=null;QueryClient.release=null;
        QueryClient.body=new String(Files.readAllBytes(Paths.get("tests/v0422/plan-history.synthetic.json")),"UTF-8");
        session.loadPlan();await(()->!session.planLoading);
        check(session.plan!=null&&session.plan.dataAsOf!=null,"actual plan client and session commit");
        QueryClient.status=401;session.loadPlan();await(()->!session.planLoading);
        check(session.plan==null&&session.daily(Metric.USAGE,30).data==null,"actual HTTP401 clears both result domains");
        QueryClient.status=0;QueryClient.body="{units:'credits',data:["+row+"]}";
        session.loadDaily(Metric.USAGE,7);await(()->session.pending==null);
        Store.pref.put("query_auth_state","EXPIRED");Handler.drain();
        check(session.daily(Metric.USAGE,7).data==null,"external query expiry invalidates actual-session cache");
        System.out.println("PASS V0.42.5 integration "+checks+" session + real clients/parsers; synthetic HTTP and identity boundaries");
    }
    // Observe only the actual client's in-flight atomic to wait for the intentionally rejected callback.
    static final class ActivityUsageClientTestBusy {
        static boolean busy(){try{java.lang.reflect.Field f=ActivityUsageClient.class.getDeclaredField("busy");f.setAccessible(true);return ((java.util.concurrent.atomic.AtomicBoolean)f.get(null)).get();}catch(Exception e){throw new AssertionError(e);}}
    }
}
