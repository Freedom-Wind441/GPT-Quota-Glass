package com.shwan.quotaglass;

import android.view.*;
import android.widget.*;
import android.app.AlertDialog;
import com.shwan.quotaglass.core.PlanUsage;
import com.shwan.quotaglass.data.PlanUsageParser;
import java.nio.file.*;
import java.lang.reflect.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class PlanUsageUiTest {
    static int checks;
    static void check(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
    static Object field(Object target,String name)throws Exception{Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}
    static View named(View view,String text){return AnalysisUiTest.named(view,text);}
    static String text(View view){
        String result=view instanceof TextView?((TextView)view).getText().toString()+"\n":"";
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)result+=text(((ViewGroup)view).getChildAt(i));
        return result;
    }
    static PlanUsageClient.Outcome outcome(PlanUsageClient.Status status,PlanUsage data){
        return new PlanUsageClient.Outcome(status,data,Store.pref.getString(QuotaHistoryStore.ACCOUNT,""),QueryState.revision);
    }
    static void complete(PlanUsageClient.Outcome outcome){PlanUsageClient.callbacks.remove(0).accept(outcome);View.drain();}
    public static void main(String[]args)throws Exception{
        MainActivity activity=new MainActivity();AtomicBoolean active=new AtomicBoolean(true);
        PlanUsagePage page=new PlanUsagePage(activity,active::get);page.onAttachedToWindow();
        check(PlanUsageClient.callbacks.isEmpty(),"no automatic network request on construction/attach");
        PlanUsage data=PlanUsageParser.parse(new String(Files.readAllBytes(Paths.get("tests/v0422/plan-history.synthetic.json")),"UTF-8"));
        page.load();page.load();check(PlanUsageClient.callbacks.size()==1,"repeated tap cannot queue duplicate request");
        check(!((TextView)field(page,"fetch")).isEnabled(),"fetch disabled during read");
        complete(outcome(PlanUsageClient.Status.READY,data));
        check(text(page).contains("100.8%")&&text(page).contains("近似值"),"over-100 amount and approximate status displayed");
        check(text(page).contains("部分周期尚未提供")&&text(page).contains("统计尚未齐全"),"coverage and period accounting incompleteness retained");
        named(page,"查看分项").performClick();
        check(text(page).contains("synthetic-model-a")&&text(page).contains("70%")&&text(page).contains("<0.1%"),"breakdown percentages retain full-period denominator and small positives");
        ((View)field(page,"grouping")).performClick();
        AlertDialog dialog=(AlertDialog)field(page,"dialog");dialog.select(1);View.drain();
        check(text(page).contains("子智能体")&&text(page).contains("20%"),"dimension switch uses matching server rows");
        ((GlassSegmentedControl)field(page,"windows")).getChildAt(1).performClick();
        check(text(page).contains("占本周期额度 —"),"unknown total is not displayed as zero");
        named(page,"查看分项").performClick();check(text(page).contains("该周期暂未提供此分项"),"missing attribution never borrows another period");
        page.load();complete(outcome(PlanUsageClient.Status.NETWORK,null));
        check(text(page).contains("仍显示旧数据，截至"),"failure preserves data with its old freshness");
        page.load();complete(outcome(PlanUsageClient.Status.PAYLOAD,null));
        check(text(page).contains("格式暂不兼容"),"contract drift shown explicitly");
        page.load();PlanUsageClient.Outcome late=outcome(PlanUsageClient.Status.READY,data);
        Store.pref.edit().putString(QuotaHistoryStore.ACCOUNT,"different-account").apply();QueryState.revision++;
        Store.pref.fire(QuotaHistoryStore.ACCOUNT);complete(late);
        check(!text(page).contains("synthetic-model-a")&&!text(page).contains("100.8%"),"account switch clears old data and rejects late completion");
        page.load();complete(outcome(PlanUsageClient.Status.UNSUPPORTED,null));
        check(text(page).contains("暂不能读取")&&!text(page).contains("占本周期额度"),"unsupported account does not create sample or zero rows");
        page.load();complete(outcome(PlanUsageClient.Status.READY,new PlanUsage(null,null,false,true,null,data.periods)));
        check(text(page).contains("尚未就绪")&&!text(page).contains("占本周期额度"),"missing data-as-of suppresses ungrounded period display");
        active.set(false);page.load();check(PlanUsageClient.callbacks.isEmpty(),"hidden owner cannot trigger read");active.set(true);
        page.load();page.onDetachedFromWindow();complete(outcome(PlanUsageClient.Status.READY,data));
        check(field(page,"data")==null,"detached page rejects completion and releases data");
        MainActivity main=new MainActivity();QuotaAnalysisPage local=new QuotaAnalysisPage(main);local.onAttachedToWindow();View.drain();
        Object chart=field(local,"chart");((GlassSegmentedControl)field(local,"sources")).getChildAt(1).performClick();
        check(main.analysisMode==1&&((View)field(local,"localBody")).getVisibility()==View.GONE,"source switch hides local controls as one surface");
        check(PlanUsageClient.callbacks.isEmpty(),"source switch still does not auto-fetch");
        ((GlassSegmentedControl)field(local,"sources")).getChildAt(0).performClick();View.drain();
        check(field(local,"chart")==chart&&main.analysisMode==0,"return to local preserves its chart owner");
        System.out.println("PASS PlanUsage UI "+checks+" explicit framework/callback checks; no live account or Android claim");
    }
}
