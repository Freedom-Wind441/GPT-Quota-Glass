"""Actual dialog binding + extracted UiStyle window owner; framework substitutes only."""
from pathlib import Path
import runpy, subprocess

root = Path(__file__).resolve().parents[1]
scope = runpy.run_path(str(root / 'tests/verify_v0404.py'))
files = dict(scope['files'])
base = root / 'build/v0405-dialog-src'
out = root / 'build/v0405-dialog'
src = root / 'src/com/shwan/quotaglass'
extract = scope['method']
ui = (src / 'UiStyle.java').read_text(encoding="utf-8")

files['android/graphics/Canvas.java'] = 'package android.graphics;public class Canvas{}'
files['android/graphics/Rect.java'] = 'package android.graphics;public class Rect{}'
files['android/graphics/RectF.java'] = 'package android.graphics;public class RectF{public RectF(Rect r){}}'
files['android/graphics/drawable/Drawable.java'] = 'package android.graphics.drawable;public class Drawable{public android.graphics.Rect getBounds(){return new android.graphics.Rect();}public void draw(android.graphics.Canvas c){}}'
files['android/graphics/drawable/LayerDrawable.java'] = 'package android.graphics.drawable;public class LayerDrawable extends Drawable{final Drawable[] children;public LayerDrawable(Drawable[] c){children=c;}public void draw(android.graphics.Canvas c){for(Drawable d:children)d.draw(c);}}'
files['android/graphics/drawable/GradientDrawable.java'] = 'package android.graphics.drawable;public class GradientDrawable extends Drawable{public int color;public void setColor(int c){color=c;}}'
files['android/view/Window.java'] = files['android/view/Window.java'].replace('public int radius;', 'public android.graphics.drawable.Drawable background;public void setBackgroundDrawable(android.graphics.drawable.Drawable d){background=d;}public int radius;')
files['com/shwan/quotaglass/GlassTouch.java'] = '''package com.shwan.quotaglass;class GlassTouch{static int creates,observes,releases,draws;boolean active;GlassTouch(android.view.View v){creates++;}void observe(){if(!active){observes++;active=true;}}void release(){if(active){releases++;active=false;}}void draw(android.graphics.Canvas c,android.graphics.RectF b,int radius){if(active)draws++;}}'''
files['com/shwan/quotaglass/UiStyleProbe.java'] = '''package com.shwan.quotaglass;import android.content.*;import android.view.*;import android.graphics.drawable.*;
class UiStyleProbe{static int mode(Context c){return c.material;}static int dp(Context c,int n){return n;}static GradientDrawable round(int c,int radius){GradientDrawable d=new GradientDrawable();d.setColor(c);return d;}
private static final java.util.WeakHashMap<Window,java.lang.ref.WeakReference<DialogSurface>> dialogSurfaces=new java.util.WeakHashMap<>();
''' + extract(ui, 'static void dialogSurface(') + extract(ui, 'private static final class DialogSurface ') + '\n}'
files['com/shwan/quotaglass/DialogOwnerTest.java'] = '''package com.shwan.quotaglass;import android.content.*;import android.view.*;import android.graphics.drawable.*;
public class DialogOwnerTest{
static int checks;static void check(boolean v,String why){checks++;if(!v)throw new AssertionError(why);}
public static void main(String[] args){
 Context c=new Context();Window w=new Window(c);ThemeColors colors=new ThemeColors();
 UiStyleProbe.dialogSurface(w,colors);w.decor.attach();Object background=w.background;
 for(int i=0;i<100;i++){
  c.material=i%3;c.transparency=i;colors.tint=0xff220000+i;
  UiStyleProbe.dialogSurface(w,colors);
  check(c.manager.listeners.size()==1&&c.manager.registrations==1,"one window blur listener across live updates");
  check(w.decor.listeners.size()==2&&w.background==background&&GlassTouch.creates==1,"stable background and one light owner");
 }
 c.material=0;c.transparency=50;colors.tint=0xffabcdef;UiStyleProbe.dialogSurface(w,colors);
 w.background.draw(new android.graphics.Canvas());check(GlassTouch.draws==1,"same light remains live");
 c.manager.emit(false);GradientDrawable latest=new GradientDrawable();DialogBlur.bind(w,latest,colors);
 check(latest.color>>>24==255&&w.radius==0,"update while capability disabled stays opaque");
 colors.tint=0xff123456;DialogBlur.bind(w,latest,colors);c.manager.emit(true);
 check((latest.color&0xffffff)==0x123456&&(latest.color>>>24)==215&&w.radius==14,"existing listener uses latest params not original capture");
 java.util.function.Consumer<Boolean> old=c.manager.listeners.get(0);w.decor.detach();int painted=latest.color;old.accept(false);
 check(c.manager.listeners.isEmpty()&&latest.color==painted&&GlassTouch.releases==1,"detach releases both owners and ignores old callback");
 w.decor.attach();old.accept(false);check(c.manager.listeners.size()==1&&latest.color>>>24==215,"reattach one listener and stale epoch rejected");
 c.manager.failRemove=true;w.decor.detach();w.decor.attach();UiStyleProbe.dialogSurface(w,colors);
 check(c.manager.listeners.size()==1&&c.manager.registrations==2&&w.radius==0,"failed unregister update cannot duplicate or restore blur prematurely");
 c.manager.failRemove=false;w.decor.detach();w.decor.attach();
 check(c.manager.listeners.size()==1&&w.decor.listeners.size()==2&&w.radius==14,"bounded cleanup and recovery");
 w.decor.detach();check(c.manager.listeners.isEmpty(),"final release");
 System.out.println("PASS dialog live-update owner "+checks+" assertions: production DialogBlur + extracted production UiStyle owner, not Android pixels");
}}
'''
for name, content in files.items():
    p = base / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding="utf-8")
out.mkdir(parents=True, exist_ok=True)
sources = list(base.rglob('*.java')) + [src / 'DialogBlur.java', src / 'GlassTransparency.java', src / 'AppearancePolicy.java']
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(out),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(out),'com.shwan.quotaglass.DialogOwnerTest'],check=True)
