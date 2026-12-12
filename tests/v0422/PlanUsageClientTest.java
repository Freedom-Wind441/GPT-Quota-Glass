package com.shwan.quotaglass;
import android.content.Context;
import java.nio.file.*;
import java.util.concurrent.*;
public class PlanUsageClientTest {
    static int checks;
    static Context context=new Context();
    static BlockingQueue<PlanUsageClient.Outcome> results=new LinkedBlockingQueue<>();
    static void check(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    static PlanUsageClient.Outcome take()throws Exception{
        PlanUsageClient.Outcome result=results.poll(3,TimeUnit.SECONDS);if(result==null)throw new AssertionError("Missing callback");return result;
    }
    static PlanUsageClient.Outcome fetch()throws Exception{PlanUsageClient.fetch(context,results::add);return take();}
    public static void main(String[]args)throws Exception{
        QueryClient.body=new String(Files.readAllBytes(Paths.get("tests/v0422/plan-history.synthetic.json")),"UTF-8");
        PlanUsageClient.Outcome result=fetch();
        check(result.status==PlanUsageClient.Status.READY&&result.data.periods.size()==2,"real coordinator parses response");
        check(QueryClient.path.equals("/backend-api/wham/usage/plan_limit_history?days=7"),"fixed read-only path and lookback");
        check(PlanUsageClient.current(context,result),"receipt belongs to current account generation");
        for(int code:new int[]{401,403,404,429,503}){
            QueryClient.status=code;result=fetch();
            PlanUsageClient.Status expected=code==401?PlanUsageClient.Status.AUTH:code==403||code==404?PlanUsageClient.Status.UNSUPPORTED:code==429?PlanUsageClient.Status.LIMITED:PlanUsageClient.Status.NETWORK;
            check(result.status==expected&&result.data==null,"HTTP status classified without credential/history write "+code);
        }
        QueryClient.status=0;String valid=QueryClient.body;QueryClient.body="not-json";
        check(fetch().status==PlanUsageClient.Status.PAYLOAD,"malformed payload does not become zero");QueryClient.body=valid;
        QueryClient.large=true;check(fetch().status==PlanUsageClient.Status.PAYLOAD,"bounded body classified as format failure");QueryClient.large=false;
        Vault.fail=true;int before=QueryClient.calls;
        check(fetch().status==PlanUsageClient.Status.AUTH&&QueryClient.calls==before,"unavailable credential does not send request");Vault.fail=false;
        QueryClient.entered=new CountDownLatch(1);QueryClient.release=new CountDownLatch(1);
        PlanUsageClient.fetch(context,results::add);check(QueryClient.entered.await(2,TimeUnit.SECONDS),"first request entered fixture transport");
        PlanUsageClient.fetch(context,results::add);check(take().status==PlanUsageClient.Status.BUSY,"single-flight guard rejects second owner request");
        QueryState.epoch++;QueryClient.release.countDown();result=take();
        check(!PlanUsageClient.current(context,result),"old-generation completion cannot be consumed");
        QueryClient.entered=null;QueryClient.release=null;before=QueryClient.calls;
        synchronized(Vault.class){PlanUsageClient.fetch(context,results::add);QueryState.epoch++;}
        check(take().status==PlanUsageClient.Status.CANCELLED&&QueryClient.calls==before,"account changes before credential read cancel request");
        result=fetch();Store.owner="another-synthetic-owner";
        check(!PlanUsageClient.current(context,result),"owner key independently rejects stale result");
        System.out.println("PASS PlanUsage client "+checks+" actual coordinator checks; HTTP/Vault/identity fixtures, no real credentials or network");
    }
}
