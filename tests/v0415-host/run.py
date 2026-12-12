"""Actual controls and extracted UiStyle methods with recording native-view/drawable adapters.
No Android dispatch, OEM ripple pixels, GPU or hardware haptic claim.
"""
from pathlib import Path
import subprocess,sys,shutil
root=Path(__file__).resolve().parents[2]
base_mode='--baseline' in sys.argv
production=Path(sys.argv[-1])/'src/com/shwan/quotaglass' if base_mode else root/'src/com/shwan/quotaglass'
work=root/'build'/('v0415-baseline' if base_mode else 'v0415-host');shutil.rmtree(work,ignore_errors=True)
scope={'__file__':str(root/'tests/color-source-host/run.py'),'__name__':'fixture_reuse','sys':sys}
# Its prefix only declares explicit adapters; do not execute its old tests or writes.
code=(root/'tests/color-source-host/run.py').read_text(encoding="utf-8").split('for name, content in files.items():')[0]
# That fixture recognizes --baseline too; only its declarations are used here.
exec(code,scope);files=scope['files'];files.pop('com/shwan/quotaglass/ColorSourceTest.java',None)
files['android/content/res/Resources.java']='package android.content.res;public class Resources {public final android.util.DisplayMetrics metrics=new android.util.DisplayMetrics();public android.util.DisplayMetrics getDisplayMetrics(){return metrics;}}'
files['android/util/DisplayMetrics.java']='package android.util;public class DisplayMetrics {public float density=1;}'
files['android/graphics/Rect.java']=files['android/graphics/Rect.java'].replace('public int left,','public void set(int l,int t,int r,int b){left=l;top=t;right=r;bottom=b;}public int left,')
files['android/widget/LinearLayout.java']=files['android/widget/LinearLayout.java'].replace('extends View {','extends View implements ViewParent {public void requestDisallowInterceptTouchEvent(boolean value){}').replace('HORIZONTAL=0;','HORIZONTAL=0,VERTICAL=1;')
files['android/graphics/Color.java']='package android.graphics;public class Color {public static final int WHITE=0xffffffff;}'
files['android/graphics/ColorFilter.java']='package android.graphics;public class ColorFilter {}'
files['android/graphics/PixelFormat.java']='package android.graphics;public class PixelFormat {public static final int TRANSLUCENT=-3;}'
files['android/graphics/RectF.java']='package android.graphics;public class RectF {public float left,top,right,bottom;public void set(Rect r){left=r.left;top=r.top;right=r.right;bottom=r.bottom;}public void inset(float x,float y){left+=x;right-=x;top+=y;bottom-=y;}public float height(){return bottom-top;}}'
files['android/graphics/Path.java']='package android.graphics;public class Path {public void reset(){}public void moveTo(float x,float y){}public void lineTo(float x,float y){}}'
files['android/graphics/Paint.java']='package android.graphics;public class Paint {public static final int ANTI_ALIAS_FLAG=1;public enum Style{FILL,STROKE}public enum Align{CENTER}public int color;public Paint(int n){}public void setColor(int c){color=c;}public void setStyle(Style s){}public void setStrokeWidth(float n){}public void setTextSize(float n){}public void setTextAlign(Align a){}}'
files['android/graphics/Canvas.java']=files['android/graphics/Canvas.java'].replace('public float scale=1;','public float scale=1,left,top,right,bottom;public void drawRoundRect(RectF r,float x,float y,Paint p){left=r.left;top=r.top;right=r.right;bottom=r.bottom;}public void drawPath(Path p,Paint paint){}public void drawText(String t,float x,float y,Paint p){}')
files['android/graphics/drawable/Drawable.java']=files['android/graphics/drawable/Drawable.java'].replace('public Object callback;','public void setAlpha(int n){}public void setColorFilter(android.graphics.ColorFilter f){}public int getOpacity(){return -3;}public int getIntrinsicWidth(){return 0;}public int getIntrinsicHeight(){return 0;}public boolean getPadding(Rect r){return false;}public void setHotspot(float x,float y){}public Object callback;')
files['android/graphics/drawable/Drawable.java']=files['android/graphics/drawable/Drawable.java'].replace('Rect bounds=new Rect();','Rect box=new Rect();').replace('return bounds;','return box;')
files['android/graphics/drawable/RippleDrawable.java']=files['android/graphics/drawable/RippleDrawable.java'].replace('public void setColor(', 'public int getNumberOfLayers(){return (content==null?0:1)+(mask==null?0:1);}public void setColor(')
files['android/graphics/drawable/RippleDrawable.java']=files['android/graphics/drawable/RippleDrawable.java'].replace('public void setColor(', 'public int maskInvalidations;public void invalidateSelf(){maskInvalidations++;}public void setHotspotBounds(int l,int t,int r,int b){}public void setColor(')
files['android/view/ViewParent.java']='package android.view;public interface ViewParent {void requestDisallowInterceptTouchEvent(boolean value);}'
files['android/view/MotionEvent.java']='package android.view;public class MotionEvent {public static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_CANCEL=3,ACTION_POINTER_DOWN=5;final int action;final float x,y;public MotionEvent(int a,float x,float y){action=a;this.x=x;this.y=y;}public int getActionMasked(){return action;}public float getX(){return x;}public float getY(){return y;}}'
p='android/view/View.java';files[p]=files[p].replace('public Object parent;','public ViewParent parent;public boolean isEnabled(){return enabled;}public void setEnabled(boolean b){enabled=b;}public ViewParent getParent(){return parent;}public static final int VISIBLE=0;public void onWindowFocusChanged(boolean b){}protected void onVisibilityChanged(View v,int n){}protected void onWindowVisibilityChanged(int n){}protected void onAttachedToWindow(){}protected void onDetachedFromWindow(){}public boolean onTouchEvent(MotionEvent e){return false;}public interface OnTouchListener {boolean onTouch(View v,MotionEvent e);}public OnTouchListener touch;public void setOnTouchListener(OnTouchListener t){touch=t;}public boolean dispatchTouchEvent(MotionEvent e){return touch!=null&&touch.onTouch(this,e)||onTouchEvent(e);}public android.content.res.Resources getResources(){android.content.res.Resources r=new android.content.res.Resources();r.metrics.density=context.density;return r;}public void setClickable(boolean b){}')
files[p]=files[p].replace('d.setCallback(this);','if(d!=null)d.setCallback(this);').replace('click.onClick(this);','if(click!=null)click.onClick(this);')
files['android/widget/TextView.java']=files['android/widget/TextView.java'].replace('public void setText(', 'public boolean fontPadding;public void setIncludeFontPadding(boolean b){fontPadding=b;}public void setText(')
files['android/widget/Button.java']='package android.widget;import android.content.*;import android.graphics.drawable.*;public class Button extends TextView {public Button(Context c){super(c);setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33000000),null,null));}}'
files['android/widget/RadioButton.java']='package android.widget;public class RadioButton extends Button {public RadioButton(android.content.Context c){super(c);}}'
files['android/widget/Switch.java']='''package android.widget;import android.content.*;import android.content.res.*;import android.graphics.drawable.*;import android.view.*;public class Switch extends Button {boolean checked,down;public int jumps,forwarded,minWidth,padding;Drawable thumb,track=new GradientDrawable();public java.util.function.Consumer<Boolean> change;public Switch(Context c){super(c);}public void setSwitchMinWidth(int n){minWidth=n;}public void setSwitchPadding(int n){padding=n;}public void setThumbTintList(ColorStateList c){}public void setTrackTintList(ColorStateList c){}public void setThumbDrawable(Drawable d){thumb=d;}public Drawable getThumbDrawable(){return thumb;}public Drawable getTrackDrawable(){return track;}public void jumpDrawablesToCurrentState(){jumps++;}public boolean isChecked(){return checked;}public void setChecked(boolean b){boolean changed=checked!=b;checked=b;if(changed&&change!=null)change.accept(b);}public boolean performClick(){if(!enabled)return false;setChecked(!checked);super.performClick();return true;}public boolean onTouchEvent(MotionEvent e){forwarded++;if(!enabled)return false;int a=e.getActionMasked();if(a==0)down=true;if(a==3)down=false;if(a==1&&down){down=false;performClick();}return true;}}'''
files['com/shwan/quotaglass/ThemeColors.java']=files['com/shwan/quotaglass/ThemeColors.java'].replace('int tint=', 'int fill=0xff007aff,onFill=0xffffffff,muted=0xff555555;int tint=').replace('ThemeColors(android.content.Context c){}','ThemeColors(android.content.Context c){}ThemeColors(int seed,boolean dark){}')
files['com/shwan/quotaglass/PressMotion.java']='package com.shwan.quotaglass;class PressMotion {static int installs,events;static void install(android.view.View v){installs++;}static void event(android.view.View v,android.view.MotionEvent e){events++;}static float scale(android.view.View v){return 1.06f;}}'
files['com/shwan/quotaglass/GlassTouch.java']='package com.shwan.quotaglass;class GlassTouch {static int tracked;static void track(android.view.View v,android.view.MotionEvent e){tracked++;}}'
files['com/shwan/quotaglass/GlassMaterial.java']='''package com.shwan.quotaglass;import android.view.*;import android.graphics.*;class GlassMaterial {enum Role{THUMB}static boolean capturing;boolean pressed;int clear,observes,releases;GlassMaterial(View v,Role r){}void clearPress(){pressed=false;clear++;}void palette(ThemeColors c){}void touch(float x,float y){}void press(boolean b){pressed=b;}void observe(){observes++;}void release(){releases++;pressed=false;}interface Overlay{void draw(Canvas c);}void draw(Canvas c,RectF r,float radius,Object source,boolean composite,Overlay overlay){}static class Surface extends android.graphics.drawable.Drawable {GlassMaterial material;public void draw(Canvas c){}}}'''
files['com/shwan/quotaglass/UiHaptics.java']='package com.shwan.quotaglass;class UiHaptics {static int toggles,selections;static void toggle(android.view.View v,boolean b){toggles++;}static void select(android.view.View v){selections++;}static void bind(android.view.View v,android.view.View.OnClickListener l){v.setOnClickListener(l);}}'
files['com/shwan/quotaglass/InteractionMotion.java']='package com.shwan.quotaglass;class InteractionMotion {static boolean enable=true,reduce;interface Owner{void finishMotion();}static boolean enabled(){return enable;}static boolean reduced(){return reduce;}}'
source=(production/'UiStyle.java').read_text(encoding="utf-8")
def extract(signature):
 start=source.index(signature);end=source.index('{',start)+1;depth=1
 while depth:depth+=(source[end]=='{')-(source[end]=='}');end+=1
 return source[start:end]
methods=extract('static RippleDrawable ripple(')+'\n'+extract('static void touch(')
if 'private static void boundNativeButtonFeedback(' in source:
 for name in ['private static void boundNativeButtonFeedback(', 'private static RippleDrawable findRipple(', 'static boolean updateRipple(']:methods+='\n'+extract(name)
files['com/shwan/quotaglass/UiStyle.java']=files['com/shwan/quotaglass/UiStyle.java'].replace('import android.content.*;','import android.content.*;import android.content.res.ColorStateList;import android.view.*;import android.widget.*;').replace('static int dp(',methods+'\nstatic ColorStateList switchTrack(ThemeColors c){return ColorStateList.valueOf(c.tint);}static int dp(')
test_source=(root/'tests/v0415-host/FeedbackTest.java').read_text(encoding="utf-8")
if base_mode:test_source=test_source.split('  for(float density:')[0]+' }\n}\n'
files['com/shwan/quotaglass/FeedbackTest.java']=test_source
folder=work/'src'
for name,text in files.items():
 p=folder/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text, encoding="utf-8")
sources=list(folder.rglob('*.java'))+[production/(n+'.java') for n in ['LiquidSwitch','ColorChoice','ColorPreferences','PressBackground']]
classes=work/'classes';classes.mkdir()
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(classes),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(classes),'com.shwan.quotaglass.FeedbackTest',*(['baseline'] if base_mode else [])],check=True)
