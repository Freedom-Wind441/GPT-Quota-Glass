"""Actual LiquidSlider; explicit native SeekBar callback adapter, not Android input dispatch."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import sys,subprocess,shutil
root=Path(__file__).resolve().parents[2];baseline='--baseline' in sys.argv
saved=sys.argv[:];sys.argv=[sys.argv[0]]
scope={'__file__':str(root/'tests/v0415-host/run.py'),'__name__':'fixtures'}
exec((root/'tests/v0415-host/run.py').read_text(encoding="utf-8").split('test_source=')[0],scope)
sys.argv=saved;files=scope['files']
files['com/shwan/quotaglass/UiStyle.java']='''package com.shwan.quotaglass;import android.content.*;import android.content.res.*;import android.graphics.drawable.*;import android.view.*;import android.widget.*;class UiStyle {static int dp(Context c,int n){return Math.round(c.density*n);}static void font(TextView v){}static void touch(View v){}static ColorStateList switchTrack(ThemeColors t){return ColorStateList.valueOf(t.tint);}static GradientDrawable round(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(r);return d;}}'''
work=root/'build'/('v0417-slider-before' if baseline else 'v0417-slider');shutil.rmtree(work,ignore_errors=True)
production=(root/'build/v0417-baseline-source' if baseline else root)/'src/com/shwan/quotaglass'
main=source_text(production/'MainActivity.java')
if not baseline:
    assert 'if (user || brightness.tracking)' in main, 'color dialog must receive cancellation rollback'
    assert 'brightness.brightnessColor(android.graphics.Color.HSVToColor(new float[]{wheel.hue, wheel.saturation, 1f}))' in main, 'rail must receive unscaled wheel hue and saturation'
files['android/os/SystemClock.java']='package android.os;public class SystemClock {public static long uptimeMillis(){return 1000;}}'
p='android/view/MotionEvent.java';files[p]=files[p].replace('public int getActionMasked()', 'public static MotionEvent obtain(long d,long t,int a,float x,float y,int meta){return new MotionEvent(a,x,y);}public void recycle(){}public int getActionMasked()')
p='android/view/View.java';files[p]=files[p].replace('public static final int VISIBLE=0;', 'public static final int VISIBLE=0,LAYOUT_DIRECTION_RTL=1;public int getLayoutDirection(){return 0;}')
files['android/graphics/Color.java']='package android.graphics;public class Color {public static final int WHITE=-1,BLACK=0xff000000,TRANSPARENT=0;public static void colorToHSV(int c,float[] v){}public static int HSVToColor(float[] v){return 0;}}'
files['android/graphics/Shader.java']='package android.graphics;public class Shader {public enum TileMode {CLAMP}}'
files['android/graphics/LinearGradient.java']='package android.graphics;public class LinearGradient extends Shader {public static int end;public LinearGradient(float a,float b,float c,float d,int e,int f,TileMode m){end=f;}}'
p='android/graphics/Paint.java';files[p]=files[p].replace('public int color;', 'public int color;public void setShader(Shader s){}')
p='android/graphics/Canvas.java';files[p]=files[p].replace('public float scale=1,', 'public void drawRoundRect(float l,float t,float r,float b,float x,float y,Paint p){}public float scale=1,')
p='android/graphics/RectF.java';files[p]=files[p].replace('public float left,','public void set(float l,float t,float r,float b){left=l;top=t;right=r;bottom=b;}public float left,')
files['android/graphics/drawable/ColorDrawable.java']='package android.graphics.drawable;public class ColorDrawable extends Drawable {public ColorDrawable(int c){}public void draw(android.graphics.Canvas c){}}'
p='com/shwan/quotaglass/ThemeColors.java';files[p]=files[p].replace('int fill=', 'static int blend(int a,int b,float n){return a;}int card=0;int fill=')
p='com/shwan/quotaglass/UiHaptics.java';files[p]=files[p].replace('class UiHaptics {', 'class UiHaptics {static class Slider {void start(int n){}void change(android.view.View v,int n,int min,int max){}}')
files['android/widget/SeekBar.java']='''package android.widget;import android.view.*;
public class SeekBar extends View {int progress=20,min,max=100;boolean down;OnSeekBarChangeListener listener;
public interface OnSeekBarChangeListener {void onStartTrackingTouch(SeekBar b);void onStopTrackingTouch(SeekBar b);void onProgressChanged(SeekBar b,int n,boolean user);}
public SeekBar(android.content.Context c){super(c);}public int getProgress(){return progress;}public int getMin(){return min;}public int getMax(){return max;}public void setOnSeekBarChangeListener(OnSeekBarChangeListener l){listener=l;}
public void setProgress(int n){if(progress!=n){progress=n;if(listener!=null)listener.onProgressChanged(this,n,false);}}
public void setThumb(android.graphics.drawable.Drawable d){}public void setThumbOffset(int n){}public void setSplitTrack(boolean b){}
public boolean onTouchEvent(MotionEvent e){if(!enabled)return false;int a=e.getActionMasked();if(a==0){down=true;if(listener!=null)listener.onStartTrackingTouch(this);}if((a==0||a==2)&&down){progress=(int)e.getX();if(listener!=null)listener.onProgressChanged(this,progress,true);}if((a==1||a==3)&&down){down=false;if(listener!=null)listener.onStopTrackingTouch(this);}return true;}}
'''
files['com/shwan/quotaglass/SliderAudit.java']='''package com.shwan.quotaglass;import android.view.*;import android.widget.*;
public class SliderAudit {static int checks,failures;static void check(boolean b,String s){checks++;if(!b)failures++;System.out.println((b?"PASS ":"FAIL ")+s);}static void event(LiquidSlider s,int a,int x){s.onTouchEvent(new MotionEvent(a,x,20));}
public static void main(String[] args){android.content.Context c=new android.content.Context();LiquidSlider s=new LiquidSlider(c);final int[] committed={-1};s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int n,boolean u){}public void onStopTrackingTouch(SeekBar b){committed[0]=b.getProgress();}});
s.setProgress(37);event(s,3,0);check(s.getProgress()==37,"stray CANCEL preserves value before any gesture");
s.setProgress(37);event(s,0,70);event(s,3,0);check(!s.tracking&&s.getProgress()==37&&committed[0]==37,"touch CANCEL restores initial value before stop callback");
s.setProgress(37);event(s,0,70);s.onWindowFocusChanged(false);check(!s.tracking&&s.getProgress()==37&&committed[0]==37&&!s.material.pressed,"focus loss cancels the gesture and pending edit");
s.setProgress(37);event(s,0,70);s.setEnabled(false);check(!s.tracking&&s.getProgress()==37&&committed[0]==37,"disabling during drag rolls back before disabling native input");
event(s,0,90);check(!s.tracking&&!s.material.pressed&&s.getProgress()==37,"disabled control has no tracking or glass press");
s.setEnabled(true);s.setProgress(37);event(s,0,60);s.onDetachedFromWindow();check(!s.tracking&&s.getProgress()==37&&s.material.releases==1,"detach cancels and releases rendering resources");
s.onAttachedToWindow();s.setProgress(37);event(s,0,65);event(s,1,65);check(!s.tracking&&s.getProgress()==65&&committed[0]==65,"reattached control accepts and commits a normal gesture");
final int[] selected={37};s.setProgress(37);s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int n,boolean user){if(user||s.tracking)selected[0]=n;}});
event(s,0,70);event(s,2,0);event(s,3,0);check(s.getProgress()==37&&selected[0]==37,"color-picker cancellation restores both slider and selected brightness");
try {s.brightnessColor(0xff2d90ff);s.palette(new ThemeColors(c));java.lang.reflect.Method gradient=LiquidSlider.class.getDeclaredMethod("brightnessGradient",float.class,float.class,float.class);gradient.setAccessible(true);gradient.invoke(s,0f,100f,0f);check(android.graphics.LinearGradient.end==0xff2d90ff,"brightness rail preserves hue even when current palette is black");}catch(Exception e){throw new RuntimeException(e);}
System.out.println("RESULT "+checks+" checks, "+failures+" failures");if(args.length==0&&failures>0)throw new AssertionError();if(args.length>0&&failures<4)throw new AssertionError("baseline defects not reproduced");}}
'''
folder=work/'src'
for name,value in files.items():
    p=folder/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(value, encoding="utf-8")
sources=list(folder.rglob('*.java'))+[production/(n+'.java') for n in ['LiquidSlider','LiquidSwitch','ColorChoice','ColorPreferences','PressBackground']]
classes=work/'classes';classes.mkdir()
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(classes),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(classes),'com.shwan.quotaglass.SliderAudit',*(['baseline'] if baseline else [])],check=True)
