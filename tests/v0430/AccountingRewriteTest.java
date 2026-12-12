package com.shwan.quotaglass;

import android.view.*;
import android.widget.*;
import com.shwan.quotaglass.core.*;
import com.shwan.quotaglass.data.ActivityUsageParser;
import java.time.*;

public class AccountingRewriteTest {
    static int checks;
    static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static ActivityUsage data(String units,String value,int days,String freshness)throws Exception {
        LocalDate end=LocalDate.now(ZoneOffset.UTC);
        return ActivityUsageParser.parse("{units:'"+units+"',data_freshness_ts:'"+freshness+"',data:[{date:'"+end+"',models:[{model:'fixture',credits:"+value+"}]}]}", ActivityUsage.Metric.USAGE,end.minusDays(days-1),end);
    }
    public static void main(String[] args)throws Exception {
        MainActivity host=new MainActivity();ActivityUsagePage page=new ActivityUsagePage(host,()->true);page.onAttachedToWindow();View.drain();
        ActivityUsage seven=data("percent","235.996",7,"2026-10-24T00:00:00Z");
        page.load();SessionReadingTest.daily(seven,ActivityUsageClient.Status.READY,7,1000);
        String text=PlanUsageUiTest.text(page);
        check(!text.contains("暂不合计")&&text.contains("模型合计（%）")&&text.contains("236"),"percent raw day shown without misleading range sum");
        ActivityUsageChart chart=(ActivityUsageChart)PlanUsageUiTest.field(page,"chart");
        check(chart.getStateDescription().toString().contains("基准未知"),"chart accessible unit matches overview");
        SessionReadingTest.range(page,30);page.load();
        SessionReadingTest.daily(data("percent","100.683",30,"2026-10-24T00:00:00Z"),ActivityUsageClient.Status.READY,30,2000);
        text=PlanUsageUiTest.text(page);
        check(text.contains("7天与30天有差异")&&text.contains("100.7"),"same-update conflict surfaced with original result");
        check(AnalysisSession.get(host).daily(ActivityUsage.Metric.USAGE,7).data==seven,"comparison never rewrites peer cache");
        SessionReadingTest.range(page,7);check(PlanUsageUiTest.text(page).contains("236"),"range switch retains exact source snapshot");
        page.load();SessionReadingTest.daily(data("credits","0.099",7,"2026-10-24T01:00:00Z"),ActivityUsageClient.Status.READY,7,3000);
        check(((TextView)PlanUsageUiTest.field(page,"summary")).getText().toString().equals("<0.1"),"additive credit overview unchanged");
        check(PlanUsageUiTest.text(page).contains("单位不同"),"unit mismatch cannot be called equal overlap");
        page.onDetachedFromWindow();
        long now=System.currentTimeMillis();
        QuotaHistoryStore.samples.clear();
        for(int i=0;i<4;i++)QuotaHistoryStore.samples.add(new QuotaHistory.Sample(
                com.shwan.quotaglass.data.LegacyQuotaMapper.id(1),now-(4-i)*60000,
                now+(i<2?7200000:10800000),18000,i%2==0?.9:.8,QuotaSnapshot.Source.ACCOUNT_API));
        QuotaAnalysisPage local=new QuotaAnalysisPage(host);local.onAttachedToWindow();View.drain();
        ((View)PlanUsageUiTest.field(local,"sources")).performClick();((android.app.AlertDialog)PlanUsageUiTest.field(local,"activeDialog")).select(6);View.drain();
        check(PlanUsageUiTest.text(local).contains("—"),"local candidate status does not claim both cycles ongoing");
        QuotaAnalysis.Result result=(QuotaAnalysis.Result)PlanUsageUiTest.field(local,"result");
        check(result.cycles.size()==2&&Double.isNaN(result.consumed)
                &&result.cycles.stream().mapToInt(c->c.observations.size()).sum()==4,"local UI uses domain exclusion and retains all original observations");
        local.onDetachedFromWindow();
        System.out.println("PASS V0.42.8 accounting UI " + checks + " production paths; Android fixtures only");
    }
}
