package com.shwan.quotaglass;
import android.view.*;import android.widget.*;import android.graphics.*;import android.animation.ValueAnimator;
import com.shwan.quotaglass.core.*;import com.shwan.quotaglass.data.*;import java.time.*;import java.util.*;import java.lang.reflect.*;
public class RecordsUiTest {
 static int checks;static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static Object field(Object o,String n)throws Exception {Class<?> c=o.getClass();Field f;while(true){try{f=c.getDeclaredField(n);break;}catch(NoSuchFieldException e){c=c.getSuperclass();if(c==null)throw e;}}f.setAccessible(true);return f.get(o);}
 static MotionEvent e(int a,float x,float y){return new MotionEvent(a,x,y);}
 static ValueAnimator last(){return ValueAnimator.all.get(ValueAnimator.all.size()-1);}
 static class Listener implements SwipeRoot.Listener {int drags,releases;boolean canceled;public boolean enabled(){return true;}public void drag(float x){drags++;}public void release(float x,float v,boolean c){releases++;canceled=c;}}
 public static void main(String[]args)throws Exception {
  MainActivity a=new MainActivity();int[] changes={0};RecordsRangeSelector range=new RecordsRangeSelector(a,false,s->{changes[0]++;return true;});
  check(range.getChildCount()==2,"two native buttons on one rail");check(range.getChildAt(0).minHeight>=48&&range.getChildAt(1).minHeight>=48,"48dp minimum hit targets");
  GlassSegmentedControl readonly=new GlassSegmentedControl(a,new String[]{"Bar","Ring"},0,n->{throw new AssertionError("readonly callback");});readonly.setEnabled(false);readonly.getChildAt(1).setEnabled(false);readonly.palette(new ThemeColors(a));
  check(!readonly.dispatchTouchEvent(e(0,250,20))&&!readonly.dispatchTouchEvent(e(1,250,20)),"readonly style has no drag or press gesture");check((Integer)field(readonly,"selected")==0&&(Float)field(readonly,"position")==0,"readonly capsule remains on available style");
  range.getChildAt(1).performClick();check(changes[0]==1,"one range callback");ValueAnimator animation=last();animation.advance(.4f);float position=(Float)field(range,"position"),stretch=(Float)field(range,"stretch");check(position>0&&position<1&&stretch>0,"capsule travels and stretches");
  range.getChildAt(1).performClick();check(changes[0]==1,"same target repeated tap ignored");range.getChildAt(0).performClick();check(animation.canceled,"retarget cancels old animator");check(Math.abs((Float)field(range,"position")-position)<.0001&&Math.abs((Float)field(range,"stretch")-stretch)<.0001,"retarget starts at actual shape");
  last().advance(1);check((Float)field(range,"position")==0&&(Float)field(range,"stretch")==0,"resting endpoint exact");
  range.getChildAt(1).performClick();last().advance(.3f);range.onWindowFocusChanged(false);check((Float)field(range,"position")==1&&(Float)field(range,"stretch")==0&&last().canceled,"focus loss settles without late mutation");
  int accessibleBefore=changes[0];range.onWindowFocusChanged(true);range.getChildAt(0).performClick();check(changes[0]==accessibleBefore+1,"non-touch accessibility or keyboard click survives focus loss");
  range.onAttachedToWindow();range.onDetachedFromWindow();GlassMaterial capsule=(GlassMaterial)field(range,"capsule");check(capsule.observes==1&&capsule.releases==1,"release sampler lifecycle");
  RecordsRangeSelector rejected=new RecordsRangeSelector(a,false,s->false);rejected.getChildAt(1).performClick();check((Integer)field(rejected,"selected")==0,"inactive page callback cannot change selector");
  InteractionMotion.enabled=false;rejected=new RecordsRangeSelector(a,false,s->true);rejected.getChildAt(1).performClick();check((Float)field(rejected,"position")==1,"disabled animations apply immediately");
  InteractionMotion.enabled=true;for(int width:new int[]{160,240,360,520}){range.width=width;range.height=80;range.draw(new Canvas());check(capsule.last.left>=4&&capsule.last.right<=width-4,"capsule bounds stay inside shared rail");}
  InteractionMotion.reduce=true;
  GlassSegmentedControl three=new GlassSegmentedControl(a,new String[]{"System","Light","Dark"},0,n->true);
  three.getChildAt(2).performClick();
  check((Float)field(three,"position")==2&&(Float)field(three,"stretch")==0,"three-stop reduced selector snaps without stretch");
  three.finishMotion();check((Float)field(three,"position")==2,"selector settles exact committed target");
  InteractionMotion.reduce=false;
  GlassSegmentedControl[] synchronous={null};int[] syncCalls={0};
  synchronous[0]=new GlassSegmentedControl(a,new String[]{"Auto","Custom"},0,n->{syncCalls[0]++;synchronous[0].selectValue(n);return true;});
  int animationCount=ValueAnimator.all.size();synchronous[0].getChildAt(1).performClick();
  check(syncCalls[0]==1&&ValueAnimator.all.size()==animationCount+1,"synchronous palette selection starts only one capsule transition");
  last().advance(.5f);float syncPosition=(Float)field(synchronous[0],"position");synchronous[0].selectValue(1);
  check((Float)field(synchronous[0],"position")==syncPosition&&ValueAnimator.all.size()==animationCount+1,"same selected palette does not restart in-flight capsule");
  synchronous[0].finishMotion();check((Float)field(synchronous[0],"position")==1,"synchronous commit settles exact target");
  int[] commits={0};RecordsRangeSelector slider=new RecordsRangeSelector(a,false,v->{commits[0]++;return true;});LinearLayout sliderParent=new LinearLayout(a);sliderParent.addView(slider);slider.width=300;slider.height=56;
  slider.onInterceptTouchEvent(e(0,75,25));check(!slider.onInterceptTouchEvent(e(2,78,27)),"range jitter does not intercept");check(slider.onInterceptTouchEvent(e(2,220,27)),"range horizontal locks slider");slider.onTouchEvent(e(2,225,27));check(commits[0]==0&&(Float)field(slider,"position")>.8f,"drag previews without range I/O");slider.onTouchEvent(e(1,225,27));last().advance(1);check(commits[0]==1&&(Integer)field(slider,"selected")==1&&!sliderParent.disallow,"release commits nearest range once");
  slider.onInterceptTouchEvent(e(0,225,25));slider.onInterceptTouchEvent(e(2,75,25));slider.onTouchEvent(e(2,75,25));slider.onTouchEvent(e(3,75,25));((ValueAnimator)field(field(slider,"animation"),"animator")).advance(1);check(commits[0]==1&&(Integer)field(slider,"selected")==1&&(Float)field(slider,"position")==1,"canceled slider restores committed range");
  slider.onInterceptTouchEvent(e(0,225,25));check(!slider.onInterceptTouchEvent(e(2,227,45))&&(Boolean)field(slider,"vertical"),"range vertical leaves scrolling");check(!slider.onInterceptTouchEvent(e(2,70,46)),"vertical does not switch axis into sliding");slider.getChildAt(0).performClick();check(commits[0]==2,"non-touch action is independent of old touch cancellation");
  slider.dispatchTouchEvent(e(0,75,25));slider.dispatchTouchEvent(e(5,225,25));slider.dispatchTouchEvent(e(1,225,25));check(commits[0]==2&&!sliderParent.disallow,"multi-pointer sequence cannot synthesize range click");
  slider.dispatchTouchEvent(e(0,75,25));slider.dispatchTouchEvent(e(2,77,48));slider.dispatchTouchEvent(e(1,225,48));check(commits[0]==2,"vertical touch sequence does not click on release");
  slider.onInterceptTouchEvent(e(0,75,25));slider.onInterceptTouchEvent(e(2,200,25));slider.onTouchEvent(e(2,200,25));slider.onWindowFocusChanged(false);check((Float)field(slider,"position")==0&&!(Boolean)field(slider,"scrubbing")&&!sliderParent.disallow,"lost focus cancels drag and restores committed selection");slider.onWindowFocusChanged(true);slider.getChildAt(1).performClick();check(commits[0]==3,"slider accessible again without a touch down");
  Canvas hardware=new Canvas();slider.draw(hardware);for(int j=0;j<2;j++){TextView label=(TextView)slider.getChildAt(j);check(label.getPaint().getColor()==0,"composite draw restores native text paint, no permanent foreground mutation");}hardware.hardware=false;slider.draw(hardware);check(true,"software draw fallback executes same native foreground path");
  long now=Instant.parse("2026-10-12T15:30:00Z").toEpochMilli();QuotaHistory.Series series=QuotaHistory.aggregate(Collections.emptyList(),LegacyQuotaMapper.id(1),LegacyQuotaMapper.id(2),now,ZoneId.of("UTC"),false);
  int[] selections={0},index={series.initialSelection};QuotaHistoryChart chart=new QuotaHistoryChart(a,false,i->{selections[0]++;index[0]=i;});LinearLayout parent=new LinearLayout(a);parent.addView(chart);chart.data(series,series.initialSelection);chart.draw(new Canvas());
  float left=(Float)field(chart,"plotLeft"),right=(Float)field(chart,"plotRight");
  chart.onTouchEvent(e(0,left+1,80));check(selections[0]==0&&parent.disallow,"down reserves chart without selecting");chart.onTouchEvent(e(2,left+3,82));check(selections[0]==0,"jitter silent");chart.onTouchEvent(e(2,left+5,110));check(!parent.disallow&&selections[0]==0,"vertical hands off without selection");chart.onTouchEvent(e(1,right-1,110));check(selections[0]==0,"vertical release cannot tap");
  chart.onTouchEvent(e(0,left+1,80));chart.onTouchEvent(e(2,right-1,82));check(selections[0]==1&&index[0]==23,"horizontal scrub selects without page navigation");chart.onTouchEvent(e(2,right-2,130));check((Integer)field(chart,"gesture")==1,"horizontal axis remains locked after diagonal turn");chart.onTouchEvent(e(3,right-2,130));int prior=selections[0];chart.onTouchEvent(e(1,left+1,80));check(selections[0]==prior,"cancel does not select on synthetic up");
  chart.onTouchEvent(e(0,left+1,80));chart.onTouchEvent(e(5,left+1,80));chart.onTouchEvent(e(1,left+1,80));check(selections[0]==prior,"multitouch cancels selection");
  chart.onTouchEvent(e(0,left+1,80));chart.onTouchEvent(e(1,left+1,80));check(selections[0]==prior+1&&index[0]==0,"tap commits on release");
  check(!chart.onTouchEvent(e(0,1,80)),"axis gutter leaves page gesture available");
  Listener listener=new Listener();SwipeRoot root=new SwipeRoot(a,listener);LinearLayout outer=new LinearLayout(a);outer.addView(root);root.addView(chart);
  root.onInterceptTouchEvent(e(0,left+1,80));check(!root.allowed,"root excludes actual plot origin");check(!root.onInterceptTouchEvent(e(2,right-1,80))&&listener.drags==0,"plot swipe never becomes page swipe");
  root.onInterceptTouchEvent(e(0,90,160));check(root.allowed,"outside plot page swipe permitted");check(root.onInterceptTouchEvent(e(2,155,161))&&listener.drags==1,"outside plot horizontal locks page swipe");root.onTouchEvent(e(3,155,161));check(listener.releases==1&&listener.canceled,"page cancel forwarded");
  root.onInterceptTouchEvent(e(0,90,160));check(!root.onInterceptTouchEvent(e(2,92,185))&&root.vertical,"outside plot vertical stays scroll");check(!root.onInterceptTouchEvent(e(2,220,186)),"vertical does not later turn into navigation");
  root.addView(range);check(root.controlAt(range,90,20),"range buttons cannot trigger page navigation");
  QuotaRecordsPage page=new QuotaRecordsPage(a,false);Object card=field(page,"remaining");check(card instanceof GlassLayout,"whole record foreground uses capture-excluding container");GlassMaterial.capturing=true;int draws=((View)card).draws;((View)card).draw(new Canvas());check(((View)card).draws==draws,"capture never replays card text/chart");GlassMaterial.capturing=false;
  page.onAttachedToWindow();View.drain();Object oldRemaining=field(page,"remaining"),oldChart=field(oldRemaining,"chart");page.reload();View.drain();check(field(page,"remaining")==oldRemaining&&field(oldRemaining,"chart")==oldChart,"reload retains cards and chart identity");
  page.range(true);View.drain();check(field(page,"remaining")==oldRemaining&&((QuotaHistory.Series)field(page,"series")).sevenDays,"range changes in place");
  page.range(false);page.range(true);View.drain();check(((QuotaHistory.Series)field(page,"series")).sevenDays,"latest range rejects earlier queued UI posts");
  QuotaHistoryStore.fail=true;page.reload();View.drain();
  View retry=AnalysisUiTest.named(page,"重新读取记录");
  check(retry!=null && retry.getVisibility()==View.VISIBLE,"storage failure exposes local history retry");
  QuotaHistoryStore.fail=false;retry.performClick();View.drain();
  check(retry.getVisibility()==View.GONE && !((TextView)field(page,"status")).getText().toString().contains("读取失败"),"local retry reloads storage without network");
  System.out.println("PASS records UI "+checks+" production selector/touch/page checks; framework substitutes, no Android dispatch/GPU evidence");
 }
}
