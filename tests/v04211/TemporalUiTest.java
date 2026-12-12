package com.shwan.quotaglass;

import com.shwan.quotaglass.core.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;

public final class TemporalUiTest {
    static int checks;
    static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    static String text(View view){return PlanUsageUiTest.text(view);}
    static ActivityUsage fullValues(LocalDate end,Long cutoff) {
        List<ActivityUsage.Day> days=new ArrayList<>();
        for(int i=0;i<7;i++)days.add(new ActivityUsage.Day(end.minusDays(i),0d,Collections.emptyMap()));
        return new ActivityUsage(ActivityUsage.Metric.MESSAGES,end.minusDays(6),end,"count",cutoff,days);
    }
    public static void main(String[] args)throws Exception {
        MainActivity host=new MainActivity();host.activityMetric=1;
        ActivityUsagePage daily=new ActivityUsagePage(host,()->true);daily.onAttachedToWindow();View.drain();
        SessionReadingTest.metric(daily,1);
        LocalDate utc=LocalDate.now(ZoneOffset.UTC);
        long cutoff=utc.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()+1000;
        daily.load();SessionReadingTest.daily(fullValues(utc,cutoff),ActivityUsageClient.Status.READY,7,cutoff+60000);
        String body=text(daily);
        check(body.contains("7/7")&&body.contains("含未完整日期")&&body.contains("截至时未完整"),"all values cannot hide incomplete current UTC day");
        check(((TextView)PlanUsageUiTest.field(daily,"summary")).getText().toString().equals("0"),"real zero survives completeness state");
        SessionReadingTest.call(daily,"explain");
        check(body.contains("数据截至")&&host.infoBody.contains("上次成功读取")&&host.infoBody.contains("00:00")&&host.infoBody.contains("（不含）"),"read, cutoff and true UTC bounds visible");
        ActivityUsage cached=AnalysisSession.get(host).daily(ActivityUsage.Metric.MESSAGES,7).data;
        TimeZone saved=TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));daily.refreshClock();
            SessionReadingTest.call(daily,"explain");
            check(host.infoBody.contains("UTC "+utc.minusDays(6)+" 00:00")&&!text(daily).contains("今天"),"timezone refresh retains true UTC labels");
            check(AnalysisSession.get(host).daily(ActivityUsage.Metric.MESSAGES,7).data==cached&&ActivityUsageClient.callbacks.isEmpty(),"clock refresh does not fetch or rewrite cache");
        } finally {TimeZone.setDefault(saved);}
        daily.load();SessionReadingTest.daily(null,ActivityUsageClient.Status.NETWORK,7,cutoff+120000);
        check(AnalysisSession.get(host).daily(ActivityUsage.Metric.MESSAGES,7).readAt==cutoff+60000&&text(daily).contains("仍显示上次成功"),"failed read does not advance successful snapshot time");
        LocalDate yesterday=utc.minusDays(1);
        AnalysisSession.Daily oldSlot=AnalysisSession.get(host).daily(ActivityUsage.Metric.MESSAGES,7);
        oldSlot.data=fullValues(yesterday,null);oldSlot.readAt=cutoff+180000;
        oldSlot.outcome=new ActivityUsageClient.Outcome(ActivityUsageClient.Status.READY,oldSlot.data,
                Store.pref.getString(QuotaHistoryStore.ACCOUNT,""),QueryState.revision,ActivityUsage.Metric.MESSAGES,
                oldSlot.data.start,oldSlot.data.end,ActivityUsageClient.Phase.COMPLETE,200,1,oldSlot.readAt);
        daily.refreshClock();
        check(text(daily).contains("服务端未提供截止时间")&&text(daily).contains("完整性未确认")&&text(daily).contains("上次读取范围"),"UTC rollover and missing cutoff remain honest");
        daily.onDetachedFromWindow();
        host.planWindow=0;PlanUsagePage plan=new PlanUsagePage(host,()->true);plan.onAttachedToWindow();View.drain();
        long now=System.currentTimeMillis();
        PlanUsage.Period ended=new PlanUsage.Period("ended","fixture",300,now-200000,now-100000,false,0d,null);
        PlanUsage snapshot=new PlanUsage(now-150000,now-300000,true,false,null,Arrays.asList(ended));
        plan.load();SessionReadingTest.plan(snapshot,PlanUsageClient.Status.READY);
        body=text(plan);check(body.contains("周期已结束")&&body.contains("更新时进行中")&&body.contains("本周期统计尚未齐全"),"ended period preserves historical ongoing context without being current");
        SessionReadingTest.call(plan,"explain");
        check(host.infoBody.contains("上次成功读取")&&body.contains("数据截至"),"plan snapshot has separate success and cutoff");
        AnalysisSession session=AnalysisSession.get(host);long read=session.planReadAt;
        LinearLayout rows=(LinearLayout)PlanUsageUiTest.field(plan,"periods");View first=rows.getChildAt(0);
        plan.refreshClock();check(rows.getChildAt(0)==first&&PlanUsageClient.callbacks.isEmpty(),"foreground clock refresh preserves card and performs no request");
        plan.load();SessionReadingTest.plan(null,PlanUsageClient.Status.NETWORK);
        check(session.plan==snapshot&&session.planReadAt==read&&text(plan).contains("仍显示旧数据"),"failed plan refresh preserves exact snapshot and read time");
        PlanUsage unknownCutoff=new PlanUsage(null,null,true,false,null,Arrays.asList(ended));
        plan.load();SessionReadingTest.plan(unknownCutoff,PlanUsageClient.Status.READY);
        check(text(plan).contains("0%")&&text(plan).contains("截止时间未知")&&text(plan).contains("周期已结束"),"missing cutoff does not hide returned zero or pretend to know snapshot state");
        QueryState.revision++;Store.pref.fire("session");View.drain();
        check(session.plan==null&&session.planReadAt==0,"identity change clears snapshot and its timestamp together");
        plan.onDetachedFromWindow();
        System.out.println("PASS V0.42.9 temporal UI "+checks+" checks; Android/HTTP fixtures, no native-device claim");
    }
}
