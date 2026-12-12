package com.shwan.quotaglass;
import android.view.*;import android.widget.*;import com.shwan.quotaglass.core.*;import java.util.*;
/** Top offsets in the same approximate host layout; excludes Activity chrome and device rendering. */
public final class LayoutProbe {
 static int offset(View root, View target){if(root==target)return 0;if(root.getVisibility()==View.GONE)return -1;if(!(root instanceof ViewGroup))return -1;ViewGroup group=(ViewGroup)root;int y=root.getPaddingTop();for(int i=0;i<group.getChildCount();i++){View child=group.getChildAt(i);if(child.getVisibility()==View.GONE)continue;LinearLayout.LayoutParams p=child.getLayoutParams() instanceof LinearLayout.LayoutParams?(LinearLayout.LayoutParams)child.getLayoutParams():new LinearLayout.LayoutParams(-1,-2);int top=offset(child,target);if(top>=0)return y+p.topMargin+top;if(!(group instanceof LinearLayout)||((LinearLayout)group).getOrientation()==LinearLayout.VERTICAL)y+=p.topMargin+child.getMeasuredHeight()+p.bottomMargin;}return -1;}
 public static void main(String[]args)throws Exception{
  for(int lang:new int[]{0,1})for(float scale:new float[]{1,2}){
   QueryState.revision++;Store.pref.fire("session");View.drain();Store.pref.edit().putInt("language",lang).apply();
   MainActivity a=new MainActivity();a.analysisMode=1;a.accountSection=1;a.activityMetric=1;a.getResources().getConfiguration().fontScale=scale;
   QuotaAnalysisPage root=new QuotaAnalysisPage(a);AccountUsagePage wrapper=(AccountUsagePage)PlanUsageUiTest.field(root,"accountPage");ActivityUsagePage daily=(ActivityUsagePage)PlanUsageUiTest.field(wrapper,"daily");daily.onAttachedToWindow();View.drain();
   SessionReadingTest.daily(ActivityUsageUiTest.data(ActivityUsage.Metric.MESSAGES,7),ActivityUsageClient.Status.READY,7,System.currentTimeMillis());
   for(int width:new int[]{280,312,420}){root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));View chart=(View)PlanUsageUiTest.field(daily,"chart");System.out.println("daily,"+lang+","+scale+","+width+","+offset(root,chart)+","+root.getMeasuredHeight());}
   daily.onDetachedFromWindow();
   a.analysisMode=0;long now=System.currentTimeMillis();QuotaHistoryStore.samples.clear();for(int i=0;i<3;i++)QuotaHistoryStore.samples.add(new QuotaHistory.Sample(com.shwan.quotaglass.data.LegacyQuotaMapper.id(1),now-(3-i)*60000,now+3600000,18000,.9-i*.1,QuotaSnapshot.Source.ACCOUNT_API));
   QuotaAnalysisPage local=new QuotaAnalysisPage(a);local.onAttachedToWindow();View.drain();for(int width:new int[]{280,312,420}){local.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));System.out.println("local,"+lang+","+scale+","+width+","+offset(local,(View)PlanUsageUiTest.field(local,"chart"))+","+local.getMeasuredHeight());}local.onDetachedFromWindow();
  }
 }
}
