package com.shwan.quotaglass;

import android.os.Handler;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import com.shwan.quotaglass.core.GeminiReading;
import org.json.*;
import java.lang.reflect.*;

/** Production Activity execution; Android/WebView/time stand-ins, no account/network. */
public final class LifecycleTest {
    static int checks;
    static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    static Object field(Object o,String key)throws Exception{Field f=o.getClass().getDeclaredField(key);f.setAccessible(true);return f.get(o);}
    static void call(Object o,String key)throws Exception{Method m=o.getClass().getDeclaredMethod(key);m.setAccessible(true);m.invoke(o);}
    static String texts(View v){String s=v instanceof TextView?((TextView)v).getText()+"\n":"";if(v instanceof ViewGroup)for(View child:((ViewGroup)v).children)s+=texts(child);return s;}
    static GeminiWebActivity open()throws Exception{
        Handler.reset();android.content.Context.files.clear();SnapshotFile.clear();
        GeminiWebActivity a=new GeminiWebActivity();
        a.intent.putExtra("request_generation",42L);a.onCreate(null);return a;
    }
    static WebView web(GeminiWebActivity a)throws Exception{return (WebView)field(a,"web");}
    static WebResourceRequest request(final boolean main){return new WebResourceRequest(){public boolean isForMainFrame(){return main;}public android.net.Uri getUrl(){return android.net.Uri.parse("https://gemini.google.com/usage");}};}
    static void startQuery(GeminiWebActivity a)throws Exception{WebView w=web(a);w.client.onPageStarted(w,w.url,null);w.client.onPageFinished(w,w.url);}
    static String envelope(GeminiWebActivity a,String kind)throws Exception{return new JSONObject().put("kind",kind).put("requestId",field(a,"requestId")).put("account","fixture@example.test").put("pools",new JSONArray().put(new JSONObject().put("poolType","GXU_FIVE_HOURLY").put("percentageUsed",0).put("resetLabel","15:15")).put(new JSONObject().put("poolType","GXU_WEEKLY").put("percentageUsed",0.02).put("resetLabel","11月13日15:15"))).toString();}
    static void succeed(GeminiWebActivity a)throws Exception{WebView w=web(a);startQuery(a);w.reply("null");w.reply(JSONObject.quote(envelope(a,"success")));}
    static void loading()throws Exception{
        GeminiWebActivity a=open();WebView w=web(a);
        check(!((Button)field(a,"refresh")).enabled,"refresh must be disabled while official page is loading");
        call(a,"refresh");check(w.loads==1,"repeated refresh must not restart active page load");
        call(a,"showWeb");check(!((Boolean)field(a,"showingWeb")),"login must not interrupt loading refresh");a.onDestroy();
    }
    static void timeout()throws Exception{
        GeminiWebActivity a=open();Handler.advance(30000);
        check("network".equals(a.result.getStringExtra("query_error")),"stalled page load must terminate with retryable network error");
        check(((Button)field(a,"refresh")).enabled,"page load timeout re-enables retry");
        check(web(a).stops>0,"timed out page load is stopped");a.onDestroy();
    }
    static void deadlines()throws Exception{
        GeminiWebActivity a=open();WebView w=web(a);Handler.advance(10000);startQuery(a);
        w.reply("null");w.reply(JSONObject.quote(envelope(a,"pending")));
        Handler.advance(10000);
        check(!a.result.hasExtra("query_error"),"finished navigation cancels its own timeout during DOM wait");
        w.reply(JSONObject.quote(envelope(a,"pending")));Handler.advance(10001);
        check("timeout".equals(a.result.getStringExtra("query_error")),"DOM wait has its own bounded deadline");
        check(GeminiStore.current(a)==null,"timeout never invents a reading");
        call(a,"refresh");Handler.advance(19999);
        check(!((Button)field(a,"refresh")).enabled,"new refresh gets a new full navigation deadline");
        Handler.advance(1);check(((Button)field(a,"refresh")).enabled,"retry is recoverable after repeated timeout");a.onDestroy();
    }
    static void data()throws Exception{
        GeminiWebActivity a=open();succeed(a);GeminiReading r=GeminiStore.current(a);
        check(r!=null&&r.fiveUsed==0d&&r.weekUsed==2d,"actual Activity persists parsed zero and weekly reading");
        check(texts(a.content).contains("15:15")&&texts(a.content).contains("上次成功"),"reset source label and success time displayed");
        call(a,"refresh");web(a).client.onReceivedError(web(a),request(true),new WebResourceError());
        check(GeminiStore.current(a).observedAt==r.observedAt,"network failure preserves success timestamp");
        check(GeminiStore.observations(a,r).size()==1,"failed refresh creates no success record");
        check("network".equals(a.result.getStringExtra("query_error"))&&a.result.hasExtra("gemini_reading"),"caller receives old reading and current failure separately");
        check(texts(a.content).contains("0%")&&texts(a.content).contains("网络异常"),"old result remains visible with failure");a.onDestroy();
    }
    static void errors()throws Exception{
        for(int code:new int[]{429,401,403,503}){
            GeminiWebActivity a=open();WebView w=web(a);w.client.onReceivedHttpError(w,request(false),new WebResourceResponse(code));
            check(!a.result.hasExtra("query_error"),"subresource HTTP error ignored");
            w.client.onReceivedHttpError(w,request(true),new WebResourceResponse(code));
            String expected=code==429?"limited":code==503?"server":"auth";
            check(expected.equals(a.result.getStringExtra("query_error")),"main HTTP status mapped "+code);
            w.client.onPageFinished(w,w.url);check(w.callbacks.isEmpty(),"error document cannot start a successful DOM query");a.onDestroy();
        }
    }
    static void late()throws Exception{
        GeminiWebActivity a=open();startQuery(a);WebView w=web(a);String old=envelope(a,"success");w.reply("null");
        w.client.onPageStarted(w,"https://accounts.google.com/",null);w.reply(JSONObject.quote(old));
        check(GeminiStore.current(a)==null,"late JavaScript response after navigation cannot commit");
        check("account_changed".equals(a.result.getStringExtra("query_error")),"navigation reports invalidated request");a.onDestroy();
    }
    static void destroyed()throws Exception{
        GeminiWebActivity a=open();startQuery(a);WebView w=web(a);String old=envelope(a,"success");w.reply("null");a.onDestroy();
        w.reply(JSONObject.quote(old));check(GeminiStore.current(a)==null,"destroyed activity cannot write a late success");
        check(w.destroyed&&w.stops>0,"destroy releases and stops WebView");Handler.advance(60000);
        check(!a.result.hasExtra("query_error"),"destroyed activity has no queued timeout result");
    }
    static void disconnect()throws Exception{
        GeminiWebActivity a=open();succeed(a);GeminiReading r=GeminiStore.current(a);call(a,"disconnect");
        check(GeminiStore.current(a)==null&&a.result.getBooleanExtra("clear_reading",false),"disconnect clears active result before async cookies");
        check(GeminiStore.observations(a,r).size()==1,"disconnect retains account history");
        call(a,"refresh");check(web(a).loads==1,"refresh blocked until cookie removal finishes");
        CookieManager.removal.onReceiveValue(true);check(((Button)field(a,"refresh")).enabled,"disconnect completion enables later login");a.onDestroy();
    }
    static void stalledCallbacks()throws Exception{
        for (boolean polling : new boolean[]{false, true}) {
            GeminiWebActivity a=open();
            succeed(a);
            long observedAt=GeminiStore.current(a).observedAt;
            call(a,"refresh");
            WebView w=web(a);
            startQuery(a);
            String late=JSONObject.quote(envelope(a,"success"));
            if (polling) w.reply("null");
            Handler.advance(19999);
            check(!((Button)field(a,"refresh")).enabled,"active read remains locked before deadline");
            Handler.advance(1);
            check("timeout".equals(a.result.getStringExtra("query_error")),"watchdog expires without WebView callbacks");
            check(((Button)field(a,"refresh")).enabled,"watchdog restores retry");
            check(a.result.hasExtra("gemini_reading")&&!a.result.hasExtra("clear_reading"),"timeout retains last successful snapshot");
            w.reply(polling?late:"null");
            check(GeminiStore.current(a).observedAt==observedAt,"late callback cannot overwrite data after timeout");
            check(w.callbacks.isEmpty(),"late injection cannot restart polling");
            call(a,"refresh");
            check(w.loads==3,"refresh starts again after stalled callback");
            a.onDestroy();
        }
    }
    static void missingSlot()throws Exception{
        GeminiWebActivity a=open();
        startQuery(a);
        WebView w=web(a);
        w.reply("null");
        for(String empty:new String[]{null,"null",JSONObject.quote("null")}){
            w.reply(empty);
            check(!a.result.hasExtra("query_error"),"missing slot is retried without a format error");
            Handler.advance(200);
        }
        w.reply(JSONObject.quote(envelope(a,"success")));
        check(GeminiStore.current(a).weekUsed==2d,"first ready slot publishes real data");
        Handler.advance(30000);
        check(!a.result.hasExtra("query_error"),"success cancels the read watchdog");
        a.onDestroy();

        a=open();
        startQuery(a);
        w=web(a);
        w.reply("null");
        w.reply(JSONObject.quote("not-json"));
        check("payload".equals(a.result.getStringExtra("query_error")),"malformed payload still reports a format error");
        check(!a.result.hasExtra("clear_reading"),"failure without cache cannot clear the caller's prior reading");
        a.onDestroy();
    }
    static void usageRoute()throws Exception{
        GeminiWebActivity a=open();
        WebView w=web(a);
        w.url="https://gemini.google.com/u/2/app?authuser=2";
        w.client.onPageFinished(w,"https://gemini.google.com/usage");
        check(w.callbacks.isEmpty(),"a late finish from a different page does not consume the load");
        startQuery(a);
        w.reply("null");
        w.reply(JSONObject.quote(envelope(a,"route")));
        check("route".equals(a.result.getStringExtra("query_error")),"different Gemini page is not treated as signed out");
        check(texts(a.content).contains("请打开 Gemini 用量页"),"route failure prompts the usage page");
        call(a,"showWeb");
        ((ViewGroup)field(a,"webPanel")).children.get(0).performClick();
        check("https://gemini.google.com/u/2/usage?authuser=2".equals(w.url),
                "reading from the Gemini app page opens usage for the selected account");
        check((Boolean)field(a,"readAfterLoad"),"manual read continues after the usage page loads");
        a.onDestroy();
    }
    static void requestIdentity()throws Exception{
        GeminiWebActivity a=open();
        startQuery(a);
        WebView w=web(a);
        w.reply("null");
        w.reply(JSONObject.quote(new JSONObject().put("kind","pending").put("requestId","other").toString()));
        check("stale".equals(a.result.getStringExtra("query_error")),"foreign request cannot prolong polling");
        check(GeminiStore.current(a)==null,"stale response never persists a reading");
        a.onDestroy();
    }
    public static void main(String[] args)throws Exception{
        int failed=0;String[] names=args.length>0?args:new String[]{"loading","timeout","deadlines","data","errors","late","destroyed","disconnect","stalledCallbacks","missingSlot","usageRoute","requestIdentity"};
        for(String name:names)try{LifecycleTest.class.getDeclaredMethod(name).invoke(null);System.out.println("PASS "+name);}catch(InvocationTargetException e){failed++;System.out.println("FAIL "+name+": "+e.getCause());}
        System.out.println("Gemini native lifecycle: "+checks+" assertions, "+failed+" failures (host stand-ins only)");
        if(failed>0)throw new AssertionError("Lifecycle regressions: "+failed);
    }
}
