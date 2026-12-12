"""Compile the whole production GlassDock against narrow recording framework substitutes.
This exercises actual event/draw/lifecycle methods, not Android dispatch/GPU/device behavior."""
from pathlib import Path
import subprocess,json
root=Path(__file__).resolve().parents[2]
work=root/'build/dock-host';src=work/'src';src.mkdir(parents=True,exist_ok=True)
files={
'android/content/Context.java':'''package android.content;public class Context {public float density=1;}''',
'android/graphics/RectF.java':'''package android.graphics;public class RectF {public float left,top,right,bottom;public RectF(){}public void set(RectF r){set(r.left,r.top,r.right,r.bottom);}public RectF(RectF r){set(r.left,r.top,r.right,r.bottom);}public void set(float l,float t,float r,float b){left=l;top=t;right=r;bottom=b;}public float width(){return right-left;}public float height(){return bottom-top;}public float centerX(){return (left+right)/2;}public void inset(float x,float y){left+=x;right-=x;top+=y;bottom-=y;}public boolean contains(float x,float y){return x>=left&&x<right&&y>=top&&y<bottom;}}''',
'android/graphics/Path.java':'''package android.graphics;public class Path {public enum Direction{CW}public RectF bounds;public void reset(){bounds=null;}public void addRoundRect(RectF b,float x,float y,Direction d){bounds=new RectF(b);}}''',
'android/graphics/Canvas.java':'''package android.graphics;import java.util.*;public class Canvas {public boolean hardware=true,sampling;public List<String> trace=new ArrayList<>();public float scale=1;public boolean isHardwareAccelerated(){return hardware;}public int save(){trace.add("save");return 1;}public void restoreToCount(int x){trace.add("restore");}public void clipOutPath(Path p){trace.add("exclude");}public void translate(float x,float y){trace.add("translate");}public void scale(float x,float y,float px,float py){scale=x;trace.add("scale:"+x);}public void leaf(String s){trace.add((sampling?"source:":"normal:")+s);}}''',
'android/view/ViewParent.java':'''package android.view;public interface ViewParent {void requestDisallowInterceptTouchEvent(boolean b);}''',
'android/view/MotionEvent.java':'''package android.view;public class MotionEvent {public static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_CANCEL=3,ACTION_POINTER_DOWN=5;private static long clock;private final long time=clock+=16;public long getEventTime(){return time;}final int a;final float x,y;public MotionEvent(int a,float x,float y){this.a=a;this.x=x;this.y=y;}public int getActionMasked(){return a;}public float getX(){return x;}public float getY(){return y;}}''',
'android/view/ViewConfiguration.java':'''package android.view;import android.content.Context;public class ViewConfiguration {public static ViewConfiguration get(Context c){return new ViewConfiguration();}public int getScaledTouchSlop(){return 8;}}''',
'android/view/Gravity.java':'''package android.view;public class Gravity {public static final int CENTER=17;}''',
'android/view/View.java':'''package android.view;import android.content.Context;import android.graphics.Canvas;public class View {public static final int IMPORTANT_FOR_ACCESSIBILITY_NO=2;protected Context context;int width=328,height=68;public ViewParent parent;public boolean clipOutline;OnClickListener click;public interface OnClickListener{void onClick(View v);}public View(Context c){context=c;}public Context getContext(){return context;}public int getWidth(){return width;}public int getHeight(){return height;}public int getLeft(){return 0;}public int getTop(){return 0;}public void setSize(int w,int h){width=w;height=h;onSizeChanged(w,h,0,0);}public ViewParent getParent(){return parent;}public Object tag;public void setTag(Object t){tag=t;}public void setElevation(float v){}public void setBackground(Object d){}public void setClipToOutline(boolean b){clipOutline=b;}public void invalidate(){}public void setMinimumHeight(int h){}public void setContentDescription(String s){}public void setStateDescription(String s){}public void setFocusable(boolean b){}public void setImportantForAccessibility(int i){}public void setSelected(boolean b){}public void setPadding(int a,int b,int c,int d){}public void setOnClickListener(OnClickListener l){click=l;}public boolean performClick(){if(click!=null)click.onClick(this);return true;}public boolean dispatchTouchEvent(MotionEvent e){return onTouchEvent(e);}public boolean onTouchEvent(MotionEvent e){return false;}public long getDrawingTime(){return 0;}public void draw(Canvas c){onDraw(c);}protected void onDraw(Canvas c){}protected void onSizeChanged(int w,int h,int ow,int oh){}protected void onAttachedToWindow(){}protected void onDetachedFromWindow(){}}''',
'android/view/ViewGroup.java':'''package android.view;import android.content.Context;import android.graphics.Canvas;import java.util.*;public class ViewGroup extends View implements ViewParent {protected List<View> children=new ArrayList<>();public boolean clipChildren=true,clipPadding=true,owned;public ViewGroup(Context c){super(c);}public void setClipChildren(boolean b){clipChildren=b;}public void setClipToPadding(boolean b){clipPadding=b;}public void addView(View v,Object p){children.add(v);v.parent=this;}public void addView(View v){addView(v,null);}public View getChildAt(int i){return children.get(i);}public int getChildCount(){return children.size();}public void setSize(int w,int h){super.setSize(w,h);for(View v:children)v.setSize(w,h);}public void requestDisallowInterceptTouchEvent(boolean b){}public boolean onInterceptTouchEvent(MotionEvent e){return false;}public boolean dispatchTouchEvent(MotionEvent e){if(e.getActionMasked()==0)owned=false;owned=onInterceptTouchEvent(e)||owned;if(owned)return onTouchEvent(e);return true;}public void draw(Canvas c){onDraw(c);dispatchDraw(c);}protected void dispatchDraw(Canvas c){for(View v:children)drawChild(c,v,0);}protected boolean drawChild(Canvas c,View v,long t){v.draw(c);return true;}}''',
'android/widget/FrameLayout.java':'''package android.widget;import android.content.Context;import android.view.ViewGroup;public class FrameLayout extends ViewGroup {public FrameLayout(Context c){super(c);}public static class LayoutParams {public LayoutParams(int w,int h){}}}''',
'android/widget/LinearLayout.java':'''package android.widget;import android.content.Context;import android.view.ViewGroup;public class LinearLayout extends ViewGroup {public LinearLayout(Context c){super(c);}public void setOrientation(int i){}public void setGravity(int i){}public static class LayoutParams {public LayoutParams(int w,int h){}public LayoutParams(int w,int h,float f){}}}''',
'android/widget/ImageView.java':'''package android.widget;import android.content.Context;import android.view.View;import android.graphics.Canvas;public class ImageView extends View {public ImageView(Context c){super(c);}public void setImageResource(int i){}public void setColorFilter(int i){}protected void onDraw(Canvas c){c.leaf("icon");}}''',
'android/widget/TextView.java':'''package android.widget;import android.content.Context;import android.view.View;import android.graphics.Canvas;public class TextView extends View {String text;public TextView(Context c){super(c);}public void setText(String s){text=s;}public void setTextSize(int i){}public void setGravity(int i){}public void setTextColor(int i){}public void setShadowLayer(float a,int b,int c,int d){}public void setTypeface(Object o){}protected void onDraw(Canvas c){c.leaf(text);}}''',
'android/view/animation/PathInterpolator.java':'''package android.view.animation;public class PathInterpolator {public PathInterpolator(float a,float b,float c,float d){}}''',
'android/view/animation/LinearInterpolator.java':'''package android.view.animation;public class LinearInterpolator {}''',
'android/animation/ValueAnimator.java':'''package android.animation;import java.util.*;public class ValueAnimator {public interface Update {void update(ValueAnimator a);}float begin,end;long duration,time;Update update;public static boolean manual;public static List<ValueAnimator> live=new ArrayList<>();public static ValueAnimator ofFloat(float start,float end){ValueAnimator a=new ValueAnimator();a.begin=start;a.end=end;return a;}public void setDuration(long l){duration=l;}public void setInterpolator(Object o){}public void addUpdateListener(Update u){update=u;}public Object getAnimatedValue(){return manual?begin+(end-begin)*time/duration:end;}public long getCurrentPlayTime(){return manual?time:duration;}public void advance(long dt){time=Math.min(duration,time+dt);update.update(this);}public void start(){live.add(this);update.update(this);}public void cancel(){live.remove(this);}}''',
'com/shwan/quotaglass/ThemeColors.java':'''package com.shwan.quotaglass;import android.content.Context;final class ThemeColors {int fg=0xff191919,card=0xfff7f8fa;ThemeColors(Context c){}}''',
'com/shwan/quotaglass/DockAppearance.java':'''package com.shwan.quotaglass;final class DockAppearance {static class Selection {int foreground=0xff191919;}static Selection selection(ThemeColors c,int mode){return new Selection();}}''',
'com/shwan/quotaglass/UiStyle.java':'''package com.shwan.quotaglass;import android.content.Context;import android.widget.TextView;final class UiStyle {static int material;static int mode(Context c){return material;}static int transparency(Context c){return 50;}static int dp(Context c,int n){return Math.round(n*c.density);}static Object round(int c,int r){return null;}static void font(TextView t){}static Object typeface(Context c,boolean b){return null;}}''',
'com/shwan/quotaglass/UiStrings.java':'''package com.shwan.quotaglass;import android.content.Context;final class UiStrings {static String t(Context c,String s){return s;}}''',
'com/shwan/quotaglass/InteractionMotion.java':'''package com.shwan.quotaglass;final class InteractionMotion {static boolean enabled=true;static final int PAGE=260;interface Owner {void finishMotion();}static boolean reduce=false;static boolean reduced(){return reduce;}static long duration(long n){return n;}static boolean enabled(){return enabled;}}''',
'com/shwan/quotaglass/R.java':'''package com.shwan.quotaglass;final class R {static class drawable {static int nav_quota,nav_history,nav_display,nav_reminder,nav_settings;}}''',
'com/shwan/quotaglass/BackdropContent.java':'''package com.shwan.quotaglass;import android.content.Context;import android.view.View;final class BackdropContent extends View {BackdropContent(Context c){super(c);}}''',
'com/shwan/quotaglass/GlassMaterial.java':'''package com.shwan.quotaglass;import android.view.View;import android.graphics.*;import java.util.*;final class GlassMaterial {enum Role{NAVIGATION,SELECTION}interface Overlay{void draw(Canvas c);}static boolean available=true;static List<GlassMaterial> instances=new ArrayList<>();final Role role;final View view;float press;int releases;boolean overlay;GlassMaterial(View v,Role r){view=v;role=r;instances.add(this);}void paletteSilent(ThemeColors c){}void palette(ThemeColors c){}Runnable selectionTintChanged;void finishTint(){}DockAppearance.Selection selectionAppearance(){return DockAppearance.selection(new ThemeColors(view.getContext()),.1f);}void state(float p,float x,float y){press=p;}float dp(float n){return n*view.getContext().density;}boolean supportsLens(){return available;}void observe(){}void release(){releases++;}void draw(Canvas c,RectF b,float radius,BackdropContent source,boolean composed,Overlay o){overlay=o!=null;c.trace.add("glass:"+role);if(o!=null){c.sampling=true;o.draw(c);c.sampling=false;}}}''',
'com/shwan/quotaglass/DockHostTest.java':'''package com.shwan.quotaglass;
import android.content.Context;import android.view.*;import android.widget.*;import android.graphics.*;import android.animation.ValueAnimator;import java.lang.reflect.*;
public class DockHostTest {
 static int count,callbacks;static void check(boolean b,String s){count++;if(!b)throw new AssertionError(s);}
 static Object field(Object o,String n)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
 static float press(GlassDock d)throws Exception{return (Float)field(d,"pressProgress");}
 static GlassDock dock(int selected){Context c=new Context();GlassDock d=new GlassDock(c,new BackdropContent(c),selected,selected,i->callbacks++);FrameLayout p=new FrameLayout(c);p.addView(d);d.setSize(328,68);return d;}
 static MotionEvent e(int a,float x){return new MotionEvent(a,x,34);}
 static void trace(GlassDock d,boolean hardware)throws Exception{
  Canvas c=new Canvas();c.hardware=hardware;d.draw(c);
  boolean composite=UiStyle.material==0&&hardware&&GlassMaterial.available;
  check(c.trace.contains("exclude")==composite,"clip only composite");
  check(c.trace.contains("source:额度")==composite,"actual item layer supplied");
  if(composite){check(c.trace.indexOf("glass:NAVIGATION")<c.trace.indexOf("exclude"),"background first");check(c.trace.indexOf("exclude")<c.trace.indexOf("glass:SELECTION"),"lens above normal row");check(c.trace.stream().filter(s->s.equals("source:记录")).count()==1,"no recursive source draw");}
 }
 public static void main(String[] args)throws Exception{
  for(boolean animations:new boolean[]{false,true}){
   InteractionMotion.enabled=animations;UiStyle.material=0;GlassMaterial.available=true;GlassDock d=dock(1);
   check(!d.clipOutline&&!d.clipChildren&&!d.clipPadding,"expanded capsule not clipped by Dock");
   Object m=field(d,"material");RectF r=(RectF)field(m,"selectedBounds");trace(d,true);float width=r.width(),height=r.height();
   d.dispatchTouchEvent(e(0,123));check(press(d)==1,"selected direct hold grows");trace(d,true);
   check(Math.abs(r.width()/width-78f/56f)<.001,"whole lens width factor");check(Math.abs(r.height()/height-78f/56f)<.001,"whole lens height factor");
   Canvas c=new Canvas();d.draw(c);check(Math.abs(c.scale-1)<.001,"captured captions retain native text size");
   d.preview(1.4f);check(press(d)==0,"page preview clears hold");trace(d,true);check(Math.abs(r.height()-height)<.001,"page preview no magnification");
   d.select(1);d.dispatchTouchEvent(e(0,280));check(press(d)==0,"other tab down never grows");d.dispatchTouchEvent(e(1,280));
   LinearLayout items=(LinearLayout)field(d,"items");int before=callbacks;items.getChildAt(2).performClick();check(callbacks==before+1,"original tab click once");check(press(d)==0,"other tab tap never grows");
   d.select(1);d.dispatchTouchEvent(e(0,123));d.dispatchTouchEvent(e(2,220));check(press(d)==1,"direct scrub stays pressed");check((Boolean)field(d,"scrubbing"),"original scrub interception");
   trace(d,true);before=callbacks;d.dispatchTouchEvent(e(1,220));check(callbacks==before+1,"scrub release commits once");check(press(d)==0,"release restored");
   d.dispatchTouchEvent(e(0,123));d.dispatchTouchEvent(e(2,200));before=callbacks;d.dispatchTouchEvent(e(3,200));check(callbacks==before,"cancel no callback");check(press(d)==0,"cancel restores scale");
   d.select(1);d.currentTabPage(false);d.dispatchTouchEvent(e(0,123));check(press(d)==0,"current tab click from subpage does not grow");d.dispatchTouchEvent(e(1,123));before=callbacks;items.getChildAt(1).performClick();check(callbacks==before+1,"subpage return retains click callback");d.dispatchTouchEvent(e(0,123));d.dispatchTouchEvent(e(2,200));check(press(d)==1,"subpage direct scrub still grows");d.dispatchTouchEvent(e(3,200));d.currentTabPage(true);
   d.select(1);d.dispatchTouchEvent(e(0,123));d.onDetachedFromWindow();check(press(d)==0,"detach reset");check(!(Boolean)field(d,"scrubbing"),"detach clears scrub");check(((GlassMaterial)field(m,"outer")).releases==0,"child lifecycle separate");((View)m).getClass().getDeclaredMethod("onDetachedFromWindow").invoke(m);check(((GlassMaterial)field(m,"selectedLens")).releases==1,"child releases lens");
  }
  InteractionMotion.enabled=false;
  for(int mode:new int[]{1,2}){UiStyle.material=mode;GlassDock d=dock(0);check(d.clipOutline&&d.clipChildren,"nonliquid clipping unchanged");d.dispatchTouchEvent(e(0,280));check(press(d)==1,"nonliquid original press");trace(d,true);RectF r=(RectF)field(field(d,"material"),"selectedBounds");check(Math.abs(r.height()-50)<.001,"nonliquid no new scale");}
  UiStyle.material=0;GlassMaterial.available=false;GlassDock d=dock(1);d.dispatchTouchEvent(e(0,123));trace(d,true);RectF r=(RectF)field(field(d,"material"),"selectedBounds");check(Math.abs(r.height()-50)<.001,"unsupported lens fallback");GlassMaterial.available=true;trace(d,false);check(Math.abs(r.height()-50)<.001,"software fallback no orphan enlargement");
  for(float density:new float[]{1,1.5f,2,2.625f,3,4})for(int width:new int[]{214,280,328})for(int height:new int[]{68,80})for(int selected=0;selected<3;selected++){
   Context context=new Context();context.density=density;GlassDock sized=new GlassDock(context,new BackdropContent(context),selected,selected,i->{});
   sized.setSize(Math.round(width*density),Math.round(height*density));sized.draw(new Canvas());
   RectF b=(RectF)field(field(sized,"material"),"selectedBounds");float bw=b.width(),bh=b.height();float cx=b.centerX();
   sized.dispatchTouchEvent(new MotionEvent(0,cx,sized.getHeight()/2f));sized.draw(new Canvas());
   check(Math.abs(b.width()/bw-78f/56f)<.001,"responsive width scale");check(Math.abs(b.height()/bh-78f/56f)<.001,"responsive height scale");
   check(Math.abs(b.centerX()-cx)<.001,"center preserved at every slot");check(b.height()/2<=sized.getHeight(),"finite bounded optical size");
   sized.dispatchTouchEvent(new MotionEvent(3,cx,sized.getHeight()/2f));sized.draw(new Canvas());check(Math.abs(b.width()-bw)<.001,"responsive cancel reset");
  }
  UiStyle.material=0;InteractionMotion.enabled=true;ValueAnimator.manual=true;
  GlassDock springDock=dock(0);springDock.dispatchTouchEvent(e(0,46));
  ValueAnimator pa=(ValueAnimator)field(springDock,"pressAnimation");pa.advance(120);
  check(press(springDock)>.8f&&press(springDock)<1,"press grows progressively");
  DockSpring physics=(DockSpring)field(springDock,"spring");
  float pv=physics.value,vv=physics.velocity;
  springDock.dispatchTouchEvent(e(1,46));
  check(Math.abs(physics.value-pv)<.00001&&Math.abs(physics.velocity-vv)<.00001,"release keeps velocity and position");
  pa=(ValueAnimator)field(springDock,"pressAnimation");pa.advance(240);
  check((Float)field(springDock,"scaleProgress")<0,"release has elastic undershoot");
  check(press(springDock)==0,"undershoot never creates negative optical parameters");
  pv=physics.value;vv=physics.velocity;springDock.dispatchTouchEvent(e(0,46));
  check(Math.abs(physics.value-pv)<.00001&&Math.abs(physics.velocity-vv)<.00001,"repress interrupts without reset");
  springDock.preview(0);check(field(springDock,"pressAnimation")==null&&physics.value==0&&physics.velocity==0,"page preview clears spring");
  springDock.dispatchTouchEvent(e(0,46));pa=(ValueAnimator)field(springDock,"pressAnimation");pa.advance(200);
  springDock.dispatchTouchEvent(e(3,46));pa=(ValueAnimator)field(springDock,"pressAnimation");pa.advance(1400);
  check(physics.value==0&&physics.velocity==0&&field(springDock,"pressAnimation")==null,"cancel settles and releases callback");
  springDock.dispatchTouchEvent(e(0,46));pa=(ValueAnimator)field(springDock,"pressAnimation");pa.advance(70);
  springDock.onDetachedFromWindow();check(field(springDock,"pressAnimation")==null&&physics.value==0,"detach cancels live spring");
  ValueAnimator.manual=false;
  InteractionMotion.reduce=true;InteractionMotion.enabled=true;
  GlassDock reduced=dock(1);reduced.dispatchTouchEvent(e(0,123));
  check(press(reduced)==0,"reduced mode suppresses expanding lens pressure");
  reduced.finishMotion();check((Float)field(reduced,"position")==1,"motion change settles selected dock target");
  InteractionMotion.reduce=false;
  System.out.println("PASS production GlassDock: "+count+" pointer, scope, scale, clipping, source-layer, cancellation and lifecycle assertions (framework substitutes, no Android/device execution)");
 }
}'''
}
files.update({
 'com/shwan/quotaglass/UiHaptics.java':'package com.shwan.quotaglass;import android.view.View;class UiHaptics {static void dock(View v){}static void bind(View v,View.OnClickListener l){v.setOnClickListener(l);}}',
 'com/shwan/quotaglass/GlassTransparency.java':'package com.shwan.quotaglass;class GlassTransparency {static float opacity(float a,int b,boolean c){return a;}}',
 'com/shwan/quotaglass/DockAppearance.java':'package com.shwan.quotaglass;class DockAppearance {static class Selection {int foreground;Selection(int c){foreground=c;}}static float opacity(int mode){return .1f;}static Selection selection(ThemeColors c,float alpha){return new Selection(c.fg);}}'
})
files['android/view/View.java']=files['android/view/View.java'].replace('public static final int IMPORTANT_FOR_ACCESSIBILITY_NO=2;', 'public static final int IMPORTANT_FOR_ACCESSIBILITY_NO=2,VISIBLE=0;public boolean shown=true;public boolean isShown(){return shown;}public boolean isAttachedToWindow(){return true;}protected void onVisibilityChanged(View v,int visibility){}protected void onWindowVisibilityChanged(int visibility){}')
files['com/shwan/quotaglass/DockHostTest.java']=files['com/shwan/quotaglass/DockHostTest.java'].replace('  ValueAnimator.manual=false;', """
  springDock.dispatchTouchEvent(e(0,46));pa=(ValueAnimator)field(springDock,"pressAnimation");pa.advance(70);
  springDock.onWindowVisibilityChanged(8);check(field(springDock,"pressAnimation")==null&&physics.value==0,"hidden window cancels spring");
  springDock.dispatchTouchEvent(e(0,46));pa=(ValueAnimator)field(springDock,"pressAnimation");pa.advance(70);
  springDock.shown=false;springDock.onVisibilityChanged(springDock,8);check(field(springDock,"pressAnimation")==null&&physics.value==0,"hidden ancestor cancels spring");
  springDock.shown=true;springDock.dispatchTouchEvent(e(0,46));check(field(springDock,"pressAnimation")!=null,"shown Dock can animate again");springDock.onDetachedFromWindow();
  ValueAnimator.manual=false;""")
for name,data in files.items():
 p=src/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(data, encoding="utf-8")
actual=root/'src/com/shwan/quotaglass/GlassDock.java'
command=['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(work/'classes')]+[str(p) for p in src.rglob('*.java')]+[str(actual),str(root/"src/com/shwan/quotaglass/DockSpring.java"),str(root/"src/com/shwan/quotaglass/SpringMotion.java")]
subprocess.run(command,check=True)
subprocess.run(['java','-cp',str(work/'classes'),'com.shwan.quotaglass.DockHostTest'],check=True)
