package com.shwan.quotaglass;
import android.content.Context;
import com.shwan.quotaglass.core.ActivityUsage.Metric;
import java.time.*;
import java.util.concurrent.*;
public class ActivityUsageClientTest {
    static int checks; static Context context=new Context();
    static BlockingQueue<ActivityUsageClient.Outcome> results=new LinkedBlockingQueue<>();
    static void check(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    static ActivityUsageClient.Outcome take()throws Exception{
        ActivityUsageClient.Outcome result=results.poll(3,TimeUnit.SECONDS);if(result==null)throw new AssertionError("Missing callback");return result;
    }
    static ActivityUsageClient.Outcome fetch(Metric metric,int days)throws Exception{ActivityUsageClient.fetch(context,metric,days,results::add);return take();}
    public static void main(String[]args)throws Exception{
        QueryClient.body="{units:'relative_units',data:[]}";
        ActivityUsageClient.Outcome result=fetch(Metric.USAGE,7);
        check(result.status==ActivityUsageClient.Status.READY&&result.data.knownTotal()==null,"empty response stays unknown");
        check(QueryClient.categories&&QueryClient.path.startsWith("/backend-api/wham/usage/daily-token-usage-breakdown?"),"usage category header entrypoint and fixed GET route");
        check(QueryClient.path.contains("start_date="+LocalDate.now(ZoneOffset.UTC).minusDays(6))&&QueryClient.path.contains("end_date="+LocalDate.now(ZoneOffset.UTC)),"7 UTC dates inclusive");
        check(result.http==200&&result.phase==ActivityUsageClient.Phase.COMPLETE&&result.bytes==QueryClient.body.length(),"safe status records HTTP, phase and UTF8 bytes");
        check(ActivityUsageClient.current(context,result),"current account owns receipt");
        QueryClient.body="{data:[]}";
        for(Metric metric:new Metric[]{Metric.MESSAGES,Metric.SKILLS,Metric.PLUGINS}){
            QueryClient.categories=false;result=fetch(metric,30);
            check(result.status==ActivityUsageClient.Status.READY&&result.data.days.size()==30&&!QueryClient.categories,"30-day independent count metric, no usage header "+metric);
            check(QueryClient.path.contains("workspace_user=true")&&QueryClient.path.contains("start_date="+LocalDate.now(ZoneOffset.UTC).minusDays(29)),"consumer user scope and UTC range "+metric);
            check(metric==Metric.MESSAGES?!QueryClient.path.contains("limit"):QueryClient.path.contains(metric==Metric.SKILLS?"top_skill_limit=10":"top_plugin_limit=10"),"tool top limit only when appropriate "+metric);
        }
        for(int code:new int[]{401,403,404,429,503}){
            QueryClient.status=code;result=fetch(Metric.MESSAGES,7);
            ActivityUsageClient.Status expected=code==401?ActivityUsageClient.Status.AUTH:code==403||code==404?ActivityUsageClient.Status.UNSUPPORTED:code==429?ActivityUsageClient.Status.LIMITED:ActivityUsageClient.Status.NETWORK;
            check(result.status==expected&&result.data==null&&result.http==code,"HTTP classified without replacing old data "+code);
        }
        QueryClient.status=0;QueryClient.body="{private_account_id:'never-display-this',data:'invalid'}";
        result=fetch(Metric.MESSAGES,7);
        check(result.status==ActivityUsageClient.Status.PAYLOAD&&result.phase==ActivityUsageClient.Phase.FORMAT&&result.http==200,"parse failure retains fixed phase, no raw response field");
        QueryClient.large=true;result=fetch(Metric.MESSAGES,7);
        check(result.status==ActivityUsageClient.Status.PAYLOAD&&result.phase==ActivityUsageClient.Phase.BODY,"transport size limit classified");QueryClient.large=false;
        Vault.fail=true;int before=QueryClient.calls;result=fetch(Metric.MESSAGES,7);
        check(result.status==ActivityUsageClient.Status.AUTH&&QueryClient.calls==before,"missing credential sends no request");Vault.fail=false;
        QueryClient.body="{data:[]}";QueryClient.entered=new CountDownLatch(1);QueryClient.release=new CountDownLatch(1);
        ActivityUsageClient.fetch(context,Metric.MESSAGES,7,results::add);check(QueryClient.entered.await(2,TimeUnit.SECONDS),"first request held at HTTP boundary");
        ActivityUsageClient.fetch(context,Metric.SKILLS,30,results::add);check(take().status==ActivityUsageClient.Status.BUSY,"one in-flight across daily metrics");
        QueryState.epoch++;QueryClient.release.countDown();result=take();
        check(!ActivityUsageClient.current(context,result),"late completion rejected by generation");
        QueryClient.entered=null;QueryClient.release=null;before=QueryClient.calls;
        synchronized(Vault.class){ActivityUsageClient.fetch(context,Metric.MESSAGES,7,results::add);QueryState.epoch++;}
        check(take().status==ActivityUsageClient.Status.CANCELLED&&QueryClient.calls==before,"account changes before credential read cancel without HTTP");
        result=fetch(Metric.MESSAGES,7);Store.owner="other-synthetic-owner";
        check(!ActivityUsageClient.current(context,result),"owner independently rejects receipt");
        boolean rejected=false;try{fetch(Metric.MESSAGES,14);}catch(IllegalArgumentException expected){rejected=true;}check(rejected,"unsupported caller range cannot request");
        System.out.println("PASS ActivityUsage client "+checks+" actual coordinator checks; explicit HTTP/Vault/identity fixtures");
    }
}
