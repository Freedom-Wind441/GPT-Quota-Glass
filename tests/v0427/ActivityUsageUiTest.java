package com.shwan.quotaglass;
import android.view.*;
import android.widget.*;
import android.app.AlertDialog;
import android.graphics.Canvas;
import com.shwan.quotaglass.core.ActivityUsage;
import com.shwan.quotaglass.core.ActivityUsage.Metric;
import com.shwan.quotaglass.data.ActivityUsageParser;
import java.time.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class ActivityUsageUiTest {
    static int checks;
    static void check(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    static Object field(Object target,String name)throws Exception{return PlanUsageUiTest.field(target,name);}
    static View named(View view,String text){return AnalysisUiTest.named(view,text);}
    static String text(View view){return PlanUsageUiTest.text(view);}
    static ActivityUsageClient.Outcome outcome(ActivityUsageClient.Status status,ActivityUsage data,Metric metric){
        LocalDate end=LocalDate.now(ZoneOffset.UTC);
        return new ActivityUsageClient.Outcome(status,data,Store.pref.getString(QuotaHistoryStore.ACCOUNT,""),QueryState.revision,
                metric,end.minusDays(6),end,ActivityUsageClient.Phase.COMPLETE,status==ActivityUsageClient.Status.READY?200:503,40,System.currentTimeMillis());
    }
    static void complete(ActivityUsageClient.Outcome outcome){ActivityUsageClient.callbacks.remove(0).accept(outcome);View.drain();}
    static ActivityUsage data(Metric metric,int days)throws Exception{
        LocalDate end=LocalDate.now(ZoneOffset.UTC);
        String row=metric==Metric.USAGE?"models:[{model:'synthetic-model-a',credits:0.01}],attribution:[{thread_source:'subagent',surface:'work_desktop',turn_trigger:'user',value:0.005}]"
                :metric==Metric.MESSAGES?"models:[{model:'synthetic-message-model',turns:3}],totals:{turns:9}":"skill_usage_overviews:[{display_name:'synthetic-tool',invocation_counts:2}]";
        String raw="{units:'relative_units',data:[{date:'"+end+"',"+row+"}]}";
        return ActivityUsageParser.parse(raw,metric,end.minusDays(days-1),end);
    }
    static void metric(ActivityUsagePage page,int index)throws Exception{
        ((View)field(page,"metricButton")).performClick();((AlertDialog)field(page,"dialog")).select(index);View.drain();
    }
}
