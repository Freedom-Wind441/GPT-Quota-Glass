package com.shwan.quotaglass;
import android.view.*;import android.widget.*;
public final class TextActionTest {
 static int checks;static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static void measure(View v,int w){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));}
 public static void main(String[] args)throws Exception{
  MainActivity a=new MainActivity();int[] clicks={0};LinearLayout root=new LinearLayout(a);root.setOrientation(LinearLayout.VERTICAL);
  TextView item=AnalysisUi.compact(a,root,"全部日期 ›",()->clicks[0]++);
  check(item.getBackground()==null,"borderless action must not draw a capsule/ripple boundary");
  for(int width:new int[]{180,312,480})for(float scale:new float[]{1,1.5f,2}){
   a.getResources().getConfiguration().fontScale=scale;measure(root,width);
   check(item.getMeasuredWidth()<width,"blank trailing row space must not activate a short text action");
   check(item.getMeasuredHeight()>=48&&item.getPaddingLeft()>=8&&item.getPaddingRight()>=8,"text action keeps comfortable local padding and vertical hit size");
  }
  item.performClick();check(clicks[0]==1,"text action invokes its original callback once");
  ActivityUsagePage p=RewriteTest.daily(a);TextView diagnostics=(TextView)PlanUsageUiTest.field(p,"diagnostics"),list=(TextView)PlanUsageUiTest.field(p,"listToggle");
  check(diagnostics.getTextSize()==list.getTextSize(),"peer footer actions use the same type size");
  check(AnalysisUiTest.named(p,"‹")==null&&AnalysisUiTest.named(p,"›")==null,"date selection has no redundant left/right buttons");
  p.palette(new ThemeColors(a));check(list.getTextColors().states.length==4&&list.getTextColors().colors[1]!=list.getTextColors().getDefaultColor(),"theme refresh retains foreground-only pressed/focused/disabled feedback");check(list.getBackground()==null,"palette updates cannot restore a full-row action boundary");p.onDetachedFromWindow();
  System.out.println("PASS text actions: "+checks+" production view/measurement checks; not Android pixels");
 }
}
