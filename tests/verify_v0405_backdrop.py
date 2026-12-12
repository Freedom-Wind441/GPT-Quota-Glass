"""Run complete production BackdropContent and window state under injectable graphics substitutes."""
from pathlib import Path
import subprocess
root = Path(__file__).resolve().parents[1]
base = root/'build/v0405-backdrop-src'; out = root/'build/v0405-backdrop'
files = {
'android/content/Context.java':'package android.content;public class Context{}',
'android/content/ContextWrapper.java':'package android.content;public class ContextWrapper extends Context{Context c;public ContextWrapper(Context c){this.c=c;}public Context getBaseContext(){return c;}}',
'android/os/Build.java':'package android.os;public class Build{public static class VERSION{public static int SDK_INT=36;}}',
'android/util/Log.java':'package android.util;public class Log{public static int w(String a,String b,Throwable t){return 0;}}',
'android/graphics/Matrix.java':'package android.graphics;public class Matrix{}',
'android/graphics/drawable/Drawable.java':'package android.graphics.drawable;public class Drawable{public void setBounds(int a,int b,int c,int d){}public void draw(android.graphics.Canvas c){}}',
'android/view/ViewParent.java':'package android.view;public interface ViewParent{ViewParent getParent();}',
'android/view/View.java':'''package android.view;import android.content.*;import android.graphics.*;public class View implements ViewParent{
public static final int VISIBLE=0;protected Context context;public ViewParent parent;public int displayed,recorded;public boolean childBug;
public View(Context c){context=c;}public Context getContext(){return context;}public ViewParent getParent(){return parent;}public int getVisibility(){return VISIBLE;}public float getAlpha(){return 1;}public int getLeft(){return 0;}public int getTop(){return 0;}public int getScrollX(){return 0;}public int getScrollY(){return 0;}public int getWidth(){return 300;}public int getHeight(){return 400;}public Matrix getMatrix(){return new Matrix();}public android.graphics.drawable.Drawable getBackground(){return null;}public void invalidate(){}public void draw(Canvas c){if(childBug)throw new IllegalArgumentException("ordinary child bug");if(c instanceof RecordingCanvas)recorded++;else displayed++;}protected void onDetachedFromWindow(){}
}''',
'android/view/ViewGroup.java':'''package android.view;import android.content.*;import java.util.*;public class ViewGroup extends View{
protected final List<View> children=new ArrayList<>();public ViewGroup(Context c){super(c);}public boolean getClipChildren(){return true;}public int getChildCount(){return children.size();}public View getChildAt(int i){return children.get(i);}public void addView(View v){children.add(v);v.parent=this;}public void onViewRemoved(View v){}public void removeView(View v){children.remove(v);onViewRemoved(v);v.parent=null;}
}''',
'android/widget/FrameLayout.java':'''package android.widget;import android.view.*;import android.content.*;import android.graphics.*;public class FrameLayout extends ViewGroup{public FrameLayout(Context c){super(c);}protected void dispatchDraw(Canvas c){for(View v:children)v.draw(c);}public void draw(Canvas c){dispatchDraw(c);}}''',
'android/graphics/Canvas.java':'''package android.graphics;public class Canvas{public int depth;public boolean hardware=true;public boolean isHardwareAccelerated(){return hardware;}public int save(){return ++depth;}public int saveLayerAlpha(int a,int b,int c,int d,int alpha){return save();}public void restoreToCount(int count){depth=count-1;}public void translate(int x,int y){}public void concat(Matrix m){}public void clipRect(int a,int b,int c,int d){}public void drawColor(int c){}public void drawRenderNode(RenderNode node){node.maybe("present");}}''',
'android/graphics/RecordingCanvas.java':'package android.graphics;public class RecordingCanvas extends Canvas{}',
'android/graphics/RenderNode.java':'''package android.graphics;public class RenderNode{
public static String failName,failStage;public static int remaining,active,begins,discards;public final String name;public boolean recording;
public RenderNode(String name){this.name=name;}public void maybe(String stage){if(remaining>0&&name.equals(failName)&&stage.equals(failStage)){remaining--;throw new IllegalStateException(stage+" failure");}}
public RecordingCanvas beginRecording(int w,int h){maybe("begin");if(recording)throw new AssertionError("nested recording");recording=true;active++;begins++;return new RecordingCanvas();}public void endRecording(){maybe("end");if(recording){recording=false;active--;}}public void setPosition(int a,int b,int c,int d){maybe("position");}public void discardDisplayList(){if(recording)throw new AssertionError("discard before end");discards++;}
}''',
'com/shwan/quotaglass/GlassMaterial.java':'package com.shwan.quotaglass;class GlassMaterial{static boolean capturing;static class Surface extends android.graphics.drawable.Drawable{}}',
'com/shwan/quotaglass/ThemeColors.java':'package com.shwan.quotaglass;class ThemeColors{int background;}',
'com/shwan/quotaglass/GlassText.java':'package com.shwan.quotaglass;class GlassText extends android.view.View{GlassText(android.content.Context c){super(c);}}',
'com/shwan/quotaglass/GlassLayout.java':'package com.shwan.quotaglass;class GlassLayout extends android.view.View{GlassLayout(android.content.Context c){super(c);}}',
'com/shwan/quotaglass/ChromeScrollView.java':'package com.shwan.quotaglass;class ChromeScrollView extends android.widget.FrameLayout{ChromeScrollView(android.content.Context c){super(c);}void captureScene(android.view.View v,android.graphics.Canvas c,Runnable children){children.run();}}',
'com/shwan/quotaglass/BackdropTest.java':'''package com.shwan.quotaglass;import android.content.*;import android.view.*;import android.graphics.*;
public class BackdropTest{
static int checks;static void check(boolean v,String why){checks++;if(!v)throw new AssertionError(why);}
static class Owner extends Context implements AppearanceState.Owner{SharedPreferences p=new SharedPreferences();int notices;AppearanceState state=new AppearanceState(p,()->notices++);public AppearanceState appearanceState(){return state;}}
public static void main(String[] args){
 for(String name:new String[]{"glass-base","glass-page","glass-composed"})for(String stage:new String[]{"begin","end","position","present"}){
  if(stage.equals("present")&&!name.equals("glass-composed"))continue;
  Owner owner=new Owner();BackdropContent host=new BackdropContent(owner,0xffeeeeee);View child=new View(owner);host.addView(child);host.addView(new View(owner));Canvas canvas=new Canvas();
  java.util.Map<String,?> before=owner.p.getAll();RenderNode.failName=name;RenderNode.failStage=stage;RenderNode.remaining=1;
  host.draw(canvas);check(owner.state.config.path==0&&owner.notices==1,"graphics failure recorded at window boundary");
  check(!host.ready&&!GlassMaterial.capturing&&canvas.depth==0&&RenderNode.active==0,"drawing/recording state restored");
  check(child.displayed==1,"same-frame ordinary content directly drawn");check(owner.p.getAll().equals(before),"no preference mutation");
  int begins=RenderNode.begins;host.draw(canvas);check(RenderNode.begins==begins&&child.displayed==2,"no per-frame retry");
  RenderNode.remaining=0;owner.state.refresh(true);host.draw(canvas);
  check(host.ready&&owner.state.config.path==2&&RenderNode.active==0,"same host foreground recovery retries bounded target");
  host.onDetachedFromWindow();check(!host.ready&&host.pageSources.isEmpty()&&RenderNode.active==0,"detach releases per-page nodes");
 }
 Owner owner=new Owner();BackdropContent host=new BackdropContent(owner,0);View broken=new View(owner);broken.childBug=true;host.addView(broken);Canvas canvas=new Canvas();
 boolean propagated=false;try{host.draw(canvas);}catch(IllegalArgumentException expected){propagated=true;}
 check(propagated&&owner.notices==0&&!owner.state.degraded(),"ordinary child bug is not mislabeled as device failure");
 check(RenderNode.active==0&&!GlassMaterial.capturing&&canvas.depth==0,"ordinary child error still cleans recording");
 owner=new Owner();host=new BackdropContent(owner,0);View softwareChild=new View(owner);host.addView(softwareChild);canvas=new Canvas();canvas.hardware=false;host.draw(canvas);
 check(softwareChild.displayed==1&&!host.ready&&!owner.state.degraded(),"software snapshot does not downgrade hardware window");
 System.out.println("PASS complete production BackdropContent "+checks+" graphics-failure/cleanup/recovery assertions; substitutes, not GPU pixels");
}}
'''
}
for name, content in files.items():
    p=base/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(content, encoding="utf-8")
out.mkdir(parents=True,exist_ok=True)
sources=list(base.rglob('*.java'))+[root/'tests/safety-host/src/android/content/SharedPreferences.java']+[root/'src/com/shwan/quotaglass'/f'{n}.java' for n in ['BackdropContent','AppearanceState','AppearancePreferences','AppearancePolicy']]
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(out),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(out),'com.shwan.quotaglass.BackdropTest'],check=True)
