package com.shwan.quotaglass;
import android.graphics.Canvas;import android.view.*;import android.widget.*;import com.shwan.quotaglass.core.*;import java.util.*;
/** Executes the production daily, local and records charts with framework input substitutes. */
public final class GestureContractTest {
 static int checks;static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static Object f(Object o,String n)throws Exception{return PlanUsageUiTest.field(o,n);}
 static void e(View c,int action,float x,float y){c.onTouchEvent(new MotionEvent(action,x,y));}
 static void daily()throws Exception{
  for(int n:new int[]{7,30})for(int width:new int[]{180,300,480}){
   MainActivity a=new MainActivity();List<java.time.LocalDate> selections=new ArrayList<>();int[] details={0};
   ActivityUsageChart c=new ActivityUsageChart(a,selections::add,()->details[0]++);LinearLayout parent=new LinearLayout(a);parent.addView(c);c.width=width;c.height=200;
   ActivityUsage data=RewriteTest.sample(n);c.data(data,null);c.onDraw(new Canvas());float l=(Float)f(c,"left"),r=(Float)f(c,"right"),cell=(r-l)/n,x=l+cell*.5f;
   check(!c.ownsGesture(l-10,50),"axis gutter follows records and does not reserve chart scrubbing");
   e(c,0,x,50);check(parent.disallow,"daily plot reserves gesture until direction is known, like records");
   e(c,2,r-cell*.5f,51);check(c.selectedDay().date.equals(data.end),"horizontal scrub updates selected date during MOVE");
   e(c,2,l-30,52);check(c.selectedDay().date.equals(data.start),"horizontal scrub clamps at first day");e(c,1,r+30,52);check(c.selectedDay().date.equals(data.end)&&!parent.disallow,"UP clamps to last day and releases interception");check(details[0]==0,"scrubbing never opens a detail dialog");
   int before=selections.size();e(c,0,x,50);e(c,2,x+2,90);check(!parent.disallow,"vertical movement releases parent scroll");e(c,2,r,90);e(c,1,r,50);check(selections.size()==before,"vertical direction cannot turn into selection later");
   for(String exit:new String[]{"cancel","pointer","focus","visibility","window","disable","detach","data"}){
    e(c,0,x,50);switch(exit){case "cancel":e(c,3,x,50);break;case "pointer":e(c,5,x,50);break;case "focus":c.onWindowFocusChanged(false);break;case "visibility":c.onVisibilityChanged(c,View.GONE);break;case "window":c.onWindowVisibilityChanged(View.GONE);break;case "disable":c.setEnabled(false);c.setEnabled(true);break;case "detach":c.onDetachedFromWindow();break;default:c.data(data,null);}
    before=selections.size();e(c,1,r,50);check(!parent.disallow&&selections.size()==before,"canceled sequence is terminal: "+exit);
   }
   x=l+cell*3-.2f;e(c,0,x,50);e(c,1,x+1,51);check(c.selectedDay().date.equals(data.start.plusDays(2)),"below-slop jitter retains touched narrow cell");
   c.performClick();check(details[0]==1,"accessible click still opens details");
  }
 }
 static void local()throws Exception{
  AnalysisUiTest.seed(System.currentTimeMillis());MainActivity a=new MainActivity();QuotaAnalysisPage p=new QuotaAnalysisPage(a);p.onAttachedToWindow();View.drain();
  QuotaAnalysisChart c=(QuotaAnalysisChart)f(p,"chart");c.width=300;c.height=200;c.onDraw(new Canvas());float l=(Float)f(c,"left"),r=(Float)f(c,"right");
  e(c,0,l+1,50);e(c,2,r-1,51);check((Integer)f(p,"selected")==6,"local chart already uses horizontal scrub to last day");e(c,1,r-1,51);check(!p.disallow,"local chart releases interception on UP");
  e(c,0,l+1,50);e(c,2,l+2,100);e(c,1,l+1,100);check((Integer)f(p,"selected")==6&&!p.disallow,"local vertical drag remains scroll-only");
  e(c,0,l+1,50);e(c,3,l+1,50);e(c,1,l+1,50);check((Integer)f(p,"selected")==6,"local cancellation cannot commit selection");p.onDetachedFromWindow();
 }
 static void page()throws Exception{
  MainActivity a=new MainActivity();ActivityUsagePage p=RewriteTest.daily(a);ActivityUsage data=RewriteTest.sample(7);ActivityUsageChart c=(ActivityUsageChart)f(p,"chart");c.width=300;c.height=200;c.onDraw(new Canvas());float l=(Float)f(c,"left"),r=(Float)f(c,"right");
  e(c,0,r-1,50);e(c,2,l+1,51);e(c,1,l+1,51);
  check(a.analysisReading.daily[0].selectedDate.equals(data.start.toString()),"scrub writes the canonical reading selection");
  check(((TextView)f(p,"selectedValue")).getText().toString().contains(data.start.toString())&&((TextView)f(p,"summary")).getText().toString().equals("—"),"scrub readout follows the same unknown day");
  check(f(p,"dialog")==null,"scrub selection does not open a dialog");((View)f(p,"selectedDetails")).performClick();android.app.AlertDialog d=(android.app.AlertDialog)f(p,"dialog");check(d.title.equals("UTC "+data.start),"details use the scrubbed date");d.dismiss();check(ActivityUsageClient.callbacks.isEmpty(),"scrubbing and details do not request data");p.onDetachedFromWindow();
 }
 public static void main(String[] args)throws Exception{daily();local();page();System.out.println("PASS chart gesture contract: "+checks+" production event checks; no native dispatch claim");}
}
