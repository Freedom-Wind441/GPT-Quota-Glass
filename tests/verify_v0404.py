"""Execute production dialog binding and extracted fallback paths with framework substitutes."""
from pathlib import Path
import subprocess

root = Path(__file__).resolve().parents[1]
src = root / 'src/com/shwan/quotaglass'
base = root / 'build/v0404-host-src'
out = root / 'build/v0404-host'

def method(text, signature):
    start = text.index(signature)
    opening = text.index('{', start)
    depth, i = 1, opening + 1
    while depth:
        depth += (text[i] == '{') - (text[i] == '}')
        i += 1
    return text[start:i]

files = {
'com/shwan/quotaglass/AppearanceState.java': 'package com.shwan.quotaglass;class AppearanceState {int epoch;AppearancePolicy.Config config;void failed(int e,boolean sampling){}}',
'android/content/Context.java': '''package android.content;public class Context {public int material,transparency=50;public final android.view.WindowManager manager=new android.view.WindowManager();public <T>T getSystemService(Class<T> t){return t.cast(manager);}public java.util.concurrent.Executor getMainExecutor(){return Runnable::run;}}''',
'android/graphics/drawable/GradientDrawable.java': '''package android.graphics.drawable;public class GradientDrawable {public int color;public void setColor(int c){color=c;}}''',
'android/view/View.java': '''package android.view;import java.util.*;public class View {public interface OnAttachStateChangeListener{void onViewAttachedToWindow(View v);void onViewDetachedFromWindow(View v);}public boolean attached;public final List<OnAttachStateChangeListener> listeners=new ArrayList<>();public void addOnAttachStateChangeListener(OnAttachStateChangeListener l){listeners.add(l);}public boolean isAttachedToWindow(){return attached;}public void attach(){attached=true;for(OnAttachStateChangeListener l:listeners)l.onViewAttachedToWindow(this);}public void detach(){attached=false;for(OnAttachStateChangeListener l:listeners)l.onViewDetachedFromWindow(this);}}''',
'android/view/Window.java': '''package android.view;public class Window {public final android.content.Context context;public final View decor=new View();public int radius;public boolean failRadius;public Window(android.content.Context c){context=c;}public android.content.Context getContext(){return context;}public View getDecorView(){return decor;}public void setBackgroundBlurRadius(int r){if(failRadius)throw new IllegalStateException("radius");radius=r;}}''',
'android/view/WindowManager.java': '''package android.view;import java.util.*;import java.util.function.*;public class WindowManager {public boolean enabled=true,failRead,failRegister,failRemove;public int registrations,removals;public List<Consumer<Boolean>> listeners=new ArrayList<>();public boolean isCrossWindowBlurEnabled(){if(failRead)throw new IllegalStateException("read");return enabled;}public void addCrossWindowBlurEnabledListener(java.util.concurrent.Executor e,Consumer<Boolean> l){if(failRegister)throw new IllegalStateException("register");registrations++;listeners.add(l);}public void removeCrossWindowBlurEnabledListener(Consumer<Boolean> l){removals++;if(failRemove)throw new IllegalStateException("remove");listeners.remove(l);}public void emit(boolean b){enabled=b;for(Consumer<Boolean> l:new ArrayList<>(listeners))l.accept(b);}}''',
'android/util/Log.java': '''package android.util;public class Log {public static int w(String a,String b,Throwable t){return 0;}}''',
'com/shwan/quotaglass/ThemeColors.java': '''package com.shwan.quotaglass;class ThemeColors {int tint=0xff334455,card=0xffeeeeee;}''',
'com/shwan/quotaglass/UiStyle.java': '''package com.shwan.quotaglass;class UiStyle {static final int DESTRUCTIVE_FILL=0xffcc2222;static int mode(android.content.Context c){return c.material;}static int transparency(android.content.Context c){return c.transparency;}static int dp(android.content.Context c,int v){return v;}static int buttonFill(ThemeColors c){return 0xff225599;}}''',
}

material = (src / 'GlassMaterial.java').read_text(encoding="utf-8")
wrapper = method(material, 'void draw(\n')
release = method(material, 'private static void finishFailedNode(')
files['com/shwan/quotaglass/MaterialProbe.java'] = '''package com.shwan.quotaglass;
class MaterialProbe {
 enum Role{DESTRUCTRUCTIVE,DESTRUCTIVE,BUTTON,SELECTION,CARD}Role role=Role.CARD;
 static boolean capturing;boolean renderFailed,sampleRecording,tabsRecording;
 Object lens=new Object(),highlight=new Object(),tabsLens=new Object();
 ThemeColors colors=new ThemeColors();final Paint paint=new Paint();final Path clip=new Path();
 RenderNode sample=new RenderNode(),tabsSample=new RenderNode();boolean inject=true;
 static class Canvas {int depth,rounds,clips;int save(){return ++depth;}void restoreToCount(int count){depth=count-1;}void drawRoundRect(RectF r,float a,float b,Paint p){rounds++;}void clipPath(Path p){clips++;}}
 static class RectF{float width(){return 100;}float height(){return 40;}}
 static class Paint {enum Style{FILL}int alpha=255,color;Object shader;void setShader(Object o){shader=o;}void setStyle(Style s){}void setAlpha(int a){alpha=a;}void setColor(int c){color=c;}}
 static class Path {enum Direction{CW}void reset(){}void addRoundRect(RectF r,float a,float b,Direction d){}}
 static class RenderNode {int ends,discards;void endRecording(){ends++;}void discardDisplayList(){discards++;}}
 static class BackdropContent{}interface Overlay{void draw(Canvas c);}
 static class DockAppearance {int fill=0xff558899;static DockAppearance selection(ThemeColors c,float a){return new DockAppearance();}}
 void syncAppearance(){} void reportFailure(boolean sampling){} float paintOpacity(){return .5f;}
 void drawFrame(Canvas c,RectF b,float r,BackdropContent s,boolean composed,Overlay o){c.save();paint.setShader(new Object());sampleRecording=true;tabsRecording=true;if(inject)throw new IllegalStateException("GPU");sampleRecording=tabsRecording=false;c.restoreToCount(c.depth);}
''' + wrapper + release + '\n}'

chrome = (src / 'ChromeScrollView.java').read_text(encoding="utf-8")
scene = chrome[chrome.index('private RuntimeShader shader;'):]
dispatch = method(scene, 'protected void dispatchDraw(Canvas canvas)')
effect = method(scene, 'private RenderEffect edgeEffect(float amount)')
scene_draw = method(scene, 'private void drawScene(Canvas canvas)')
scene_release = method(scene, 'private void releaseViewport()')
files['com/shwan/quotaglass/ScrollProbe.java'] = '''package com.shwan.quotaglass;
class ScrollProbe extends ScrollFrame {
 ScrollProbe host=this;boolean edgeEnabled=true,shaderFailed,viewportFailed,viewportRecording;RuntimeShader shader;RenderEffect edgeEffect;
 AppearanceState appearance;int appearanceEpoch=-1;
 float band=80,core=60,effectBand,effectCore,effectAmount,effectRadius;
 RenderNode viewport=new RenderNode();static final String EDGE_SHADER="edge";int fades;
 int dp(int n){return n;}int getScrollY(){return 24;}int getHeight(){return 400;}int getWidth(){return 300;}
 static class Build{static class VERSION{static int SDK_INT=33;}}static class InteractionMotion{static boolean enabled(){return true;}}
 static class ScrollChromePolicy{static float smooth(float n){return n;}}
 static class RuntimeShader{static boolean fail;RuntimeShader(String s){}void setFloatUniform(String n,float v){if(fail)throw new IllegalStateException("uniform");}}
 static class RenderEffect{static int creates;static RenderEffect createRuntimeShaderEffect(RuntimeShader s,String n){creates++;return new RenderEffect();}}
 static class Canvas{int depth;boolean isHardwareAccelerated(){return true;}int save(){return ++depth;}int saveLayer(int a,int b,int c,int d,Object o){return save();}void restoreToCount(int n){depth=n-1;}void translate(int a,int b){}void drawRenderNode(RenderNode n){}}
 static class RecordingCanvas extends Canvas{}
 static class RenderNode{RenderEffect effect;boolean failEffect,failRecording;int discards;void setRenderEffect(RenderEffect e){if(failEffect)throw new IllegalStateException("effect");effect=e;}void discardDisplayList(){discards++;}RecordingCanvas beginRecording(int w,int h){if(failRecording)throw new IllegalStateException("recording");return new RecordingCanvas();}void endRecording(){}void setPosition(int a,int b,int c,int d){}}
 void fade(Canvas c,float a,int w,int h){fades++;}
''' + dispatch + scene_draw.replace('ChromeScrollView.this', 'host') + scene_release + effect + '\n}\nclass ScrollFrame{int draws;protected void dispatchDraw(ScrollProbe.Canvas c){draws++;}}'

files['com/shwan/quotaglass/CompatibilityRenderTest.java'] = '''package com.shwan.quotaglass;
import android.content.*;import android.view.*;import android.graphics.drawable.*;
public class CompatibilityRenderTest {
 static int checks;static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
 public static void main(String[] args){
  for(int mode=0;mode<3;mode++)for(int transparency:new int[]{0,50,100}){
   Context c=new Context();c.material=mode;c.transparency=transparency;Window w=new Window(c);GradientDrawable fill=new GradientDrawable();DialogBlur.bind(w,fill,new ThemeColors());
   int expected=mode==2?235:mode==0?Math.round(255*GlassTransparency.opacity(215/255f,transparency,true)):215;
   check((fill.color>>>24)==expected,"normal opacity retained");w.decor.attach();check(c.manager.registrations==1,"one attached listener");
   java.util.function.Consumer<Boolean> old=c.manager.listeners.get(0);c.manager.emit(false);check(fill.color>>>24==255&&w.radius==0,"runtime capability loss opaque");
   c.manager.emit(true);check(fill.color>>>24==expected&&w.radius==(mode==2?24:14),"capability restored from intent");
   w.decor.detach();int color=fill.color;old.accept(false);check(fill.color==color&&c.manager.listeners.isEmpty(),"detached callback ignored and removed");
   w.decor.attach();old.accept(false);check(fill.color>>>24==expected,"previous attachment callback ignored");w.decor.detach();check(c.material==mode&&c.transparency==transparency,"saved selection unchanged");
  }
  Context c=new Context();c.manager.failRegister=true;Window w=new Window(c);GradientDrawable f=new GradientDrawable();DialogBlur.bind(w,f,new ThemeColors());w.decor.attach();check(f.color>>>24==255,"observation unavailable opaque");w.decor.detach();
  c=new Context();w=new Window(c);f=new GradientDrawable();DialogBlur.bind(w,f,new ThemeColors());w.decor.attach();c.manager.failRemove=true;w.decor.detach();w.decor.attach();check(c.manager.registrations==1&&c.manager.listeners.size()==1&&f.color>>>24==255,"failed removal retains identity and prevents duplicate registration");c.manager.failRemove=false;w.decor.detach();check(c.manager.listeners.isEmpty(),"later detach retries failed removal");w.decor.attach();check(c.manager.registrations==2&&c.manager.listeners.size()==1&&f.color>>>24==215,"later attachment recovers after cleanup");w.decor.detach();
  c=new Context();c.manager.failRead=true;w=new Window(c);f=new GradientDrawable();DialogBlur.bind(w,f,new ThemeColors());check(f.color>>>24==255,"capability read failure opaque");
  c=new Context();w=new Window(c);w.failRadius=true;f=new GradientDrawable();DialogBlur.bind(w,f,new ThemeColors());check(f.color>>>24==255,"blur API failure opaque");
  MaterialProbe p=new MaterialProbe();MaterialProbe.Canvas canvas=new MaterialProbe.Canvas();int[] labels={0};p.draw(canvas,new MaterialProbe.RectF(),20,null,false,q->labels[0]++);
  check(p.renderFailed&&p.lens==null&&p.highlight==null,"advanced material disabled after failure");check(canvas.depth==0&&canvas.rounds==1&&labels[0]==1&&canvas.clips==1,"same-frame clear clipped content and drawing stack restored");
  check(p.sample.ends==1&&p.tabsSample.ends==1&&p.sample.discards==1&&!p.sampleRecording&&!p.tabsRecording,"failed recording nodes released");check(p.paint.shader==null&&p.paint.alpha==255,"paint restored");
  ScrollProbe scroll=new ScrollProbe();ScrollProbe.RuntimeShader.fail=true;scroll.dispatchDraw(new ScrollProbe.Canvas());check(scroll.shaderFailed&&scroll.shader==null&&scroll.viewport.effect==null&&scroll.fades==1&&scroll.draws==1,"uniform failure renders fade same frame");
  scroll.dispatchDraw(new ScrollProbe.Canvas());check(scroll.fades==2,"failed shader not retried next frame");
  scroll=new ScrollProbe();ScrollProbe.RuntimeShader.fail=false;scroll.dispatchDraw(new ScrollProbe.Canvas());check(!scroll.shaderFailed&&scroll.viewport.effect!=null&&scroll.fades==0,"normal spatial blur preserved");
  scroll=new ScrollProbe();scroll.viewport.failEffect=true;ScrollProbe.Canvas direct=new ScrollProbe.Canvas();scroll.dispatchDraw(direct);check(scroll.viewportFailed&&scroll.fades==1&&scroll.draws==1&&direct.depth==0&&scroll.viewport.discards==1,"effect cleanup failure uses direct fade and restores stack");scroll.dispatchDraw(direct);check(scroll.draws==2,"failed viewport is not retried");
  scroll=new ScrollProbe();scroll.viewport.failRecording=true;scroll.dispatchDraw(new ScrollProbe.Canvas());check(scroll.viewportFailed&&scroll.fades==1&&scroll.draws==1,"recording failure uses direct fallback");
  System.out.println("CompatibilityRenderTest "+checks+" assertions passed (framework substitutes, no GPU claim)");
 }
}'''

for name, content in files.items():
    p = base / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding="utf-8")
out.mkdir(parents=True, exist_ok=True)
sources = list(base.rglob('*.java')) + [src / 'DialogBlur.java', src / 'GlassTransparency.java', src / 'AppearancePolicy.java']
subprocess.run(['java', '-jar', str(root.parent / 'toolchain/ecj.jar'), '-source', '8', '-target', '8', '-proc:none', '-d', str(out), *map(str,sources)], check=True)
subprocess.run(['java', '-cp', str(out), 'com.shwan.quotaglass.CompatibilityRenderTest'], check=True)
