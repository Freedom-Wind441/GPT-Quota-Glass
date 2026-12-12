"""Actual color row and press wrapper with narrow Android drawable/state spies.

The assertions cover mask wiring, object identity and palette/callback contracts.
They do not execute Android RippleDrawable rendering or claim GPU/ColorOS QA.
"""
from pathlib import Path
import shutil
import subprocess
import sys
import zipfile

root = Path(__file__).resolve().parents[2]
baseline = '--baseline' in sys.argv
work = root / 'build' / ('color-source-baseline' if baseline else 'color-source-host')
shutil.rmtree(work, ignore_errors=True)
stubs = work / 'src'
files = {
    'android/content/Context.java': '''package android.content;public class Context {public float density=1;public boolean dark,unavailable;public int systemSeed=0xff2266aa;public final SharedPreferences prefs=new SharedPreferences();}''',
    'android/content/SharedPreferences.java': '''package android.content;import java.util.*;public class SharedPreferences {public final Map<String,Integer> values=new HashMap<>();public int writes;public int getInt(String key,int fallback){return values.getOrDefault(key,fallback);}public Editor edit(){return new Editor();}public class Editor{public Editor putInt(String k,int v){values.put(k,v);return this;}public void apply(){writes++;}}}''',
    'android/content/res/ColorStateList.java': '''package android.content.res;public class ColorStateList {public final int color;private ColorStateList(int c){color=c;}public static ColorStateList valueOf(int c){return new ColorStateList(c);}}''',
    'android/graphics/Rect.java': '''package android.graphics;public class Rect {public int left,top,right=320,bottom=56;public float exactCenterX(){return (left+right)/2f;}public float exactCenterY(){return (top+bottom)/2f;}}''',
    'android/graphics/Canvas.java': '''package android.graphics;public class Canvas {public float scale=1;public int save(){return 1;}public void scale(float x,float y,float cx,float cy){scale=x;}public void restoreToCount(int n){scale=1;}public void drawCircle(float x,float y,float r,Paint p){}}''',
    'android/graphics/Paint.java': '''package android.graphics;public class Paint {public static final int ANTI_ALIAS_FLAG=1;public Paint(int f){}public void setColor(int color){}}''',
    'android/graphics/drawable/Drawable.java': '''package android.graphics.drawable;import android.graphics.*;public abstract class Drawable {public Object callback;public Rect bounds=new Rect();public int[] state=new int[0];public void setCallback(Object value){callback=value;}public Rect getBounds(){return bounds;}public void setState(int[] value){state=value;}public abstract void draw(Canvas c);}''',
    'android/graphics/drawable/DrawableWrapper.java': '''package android.graphics.drawable;import android.graphics.*;public class DrawableWrapper extends Drawable {final Drawable base;public DrawableWrapper(Drawable value){base=value;base.setCallback(this);}public Drawable getDrawable(){return base;}public void draw(Canvas c){base.draw(c);}}''',
    'android/graphics/drawable/GradientDrawable.java': '''package android.graphics.drawable;import android.graphics.*;public class GradientDrawable extends Drawable {public int color;public float radius;public void setColor(int c){color=c;}public void setCornerRadius(float value){radius=value;}public void draw(Canvas c){}}''',
    'android/graphics/drawable/RippleDrawable.java': '''package android.graphics.drawable;import android.graphics.*;import android.content.res.*;public class RippleDrawable extends Drawable {public final Drawable content,mask;public ColorStateList color;public float hotspotX,hotspotY;public int colorUpdates;public RippleDrawable(ColorStateList color,Drawable content,Drawable mask){this.color=color;this.content=content;this.mask=mask;}public void setColor(ColorStateList c){color=c;colorUpdates++;}public void setHotspot(float x,float y){hotspotX=x;hotspotY=y;}public void draw(Canvas c){}}''',
    'android/view/View.java': '''package android.view;import android.content.*;import android.graphics.*;import android.graphics.drawable.*;public class View {public static final int IMPORTANT_FOR_ACCESSIBILITY_NO=2;public final Context context;public Object parent;public int width=320,height=56,pl,pt,pr,pb,minHeight,backgroundAssignments;public boolean selected,enabled=true,focusable;public CharSequence content,stateDescription;Drawable background;public interface OnClickListener{void onClick(View v);}public OnClickListener click;public View(Context c){context=c;}public Context getContext(){return context;}public int getWidth(){return width;}public int getHeight(){return height;}public void setPadding(int l,int t,int r,int b){pl=l;pt=t;pr=r;pb=b;}public int getPaddingLeft(){return pl;}public int getPaddingTop(){return pt;}public int getPaddingRight(){return pr;}public int getPaddingBottom(){return pb;}public void setMinimumHeight(int h){minHeight=h;}public void setImportantForAccessibility(int v){}public void setFocusable(boolean b){focusable=b;}public void setSelected(boolean b){selected=b;}public boolean isSelected(){return selected;}public void setStateDescription(CharSequence s){stateDescription=s;}public void setContentDescription(CharSequence s){content=s;}public void setBackground(Drawable d){backgroundAssignments++;if(background!=null)background.setCallback(null);background=d;d.setCallback(this);}public Drawable getBackground(){return background;}public void invalidate(){}protected void onDraw(Canvas c){}public void draw(Canvas c){onDraw(c);}public void setOnClickListener(OnClickListener value){click=value;}public boolean performClick(){if(!enabled)return false;click.onClick(this);return true;}public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info){}}''',
    'android/view/Gravity.java': '''package android.view;public class Gravity {public static final int CENTER_VERTICAL=16,CENTER=17;}''',
    'android/view/accessibility/AccessibilityNodeInfo.java': '''package android.view.accessibility;public class AccessibilityNodeInfo {public CharSequence kind;public boolean checkable,checked;public void setClassName(CharSequence v){kind=v;}public void setCheckable(boolean v){checkable=v;}public void setChecked(boolean v){checked=v;}}''',
    'android/widget/LinearLayout.java': '''package android.widget;import android.content.*;import android.view.*;import java.util.*;public class LinearLayout extends View {public static final int HORIZONTAL=0;public final List<View> children=new ArrayList<>();public LinearLayout(Context c){super(c);}public void setOrientation(int v){}public void setGravity(int v){}public void addView(View v,LayoutParams p){v.parent=this;children.add(v);}public View getChildAt(int i){return children.get(i);}public int getChildCount(){return children.size();}public static class LayoutParams {public LayoutParams(int w,int h){}public LayoutParams(int w,int h,float weight){}}}''',
    'android/widget/TextView.java': '''package android.widget;import android.content.*;import android.view.*;public class TextView extends View {public CharSequence text;public int color;public TextView(Context c){super(c);}public void setText(CharSequence v){text=v;}public CharSequence getText(){return text;}public void setTextColor(int c){color=c;}public void setTextSize(int n){}public void setGravity(int n){}}''',
    'com/shwan/quotaglass/GlassText.java': '''package com.shwan.quotaglass;class GlassText extends android.widget.TextView {GlassText(android.content.Context c){super(c);}}''',
    'com/shwan/quotaglass/UiStyle.java': '''package com.shwan.quotaglass;import android.content.*;import android.graphics.drawable.*;class UiStyle {static int dp(Context c,int v){return Math.round(c.density*v);}static void font(android.widget.TextView v){}static GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}}''',
    'com/shwan/quotaglass/UiHaptics.java': '''package com.shwan.quotaglass;class UiHaptics {static void bind(android.view.View v,android.view.View.OnClickListener l){v.setOnClickListener(l);}}''',
    'com/shwan/quotaglass/UiStrings.java': '''package com.shwan.quotaglass;class UiStrings {static String t(android.content.Context c,CharSequence s){return s.toString();}}''',
    'com/shwan/quotaglass/ThemeColors.java': '''package com.shwan.quotaglass;class ThemeColors {int tint=0xffd4d9f3,fg=0xff191919,accent=0xff52618c;ThemeColors(android.content.Context c){}static boolean isDark(android.content.Context c){return c.dark;}}''',
    'com/shwan/quotaglass/Store.java': '''package com.shwan.quotaglass;class Store {static android.content.SharedPreferences p(android.content.Context c){return c.prefs;}}''',
    'com/shwan/quotaglass/SystemPalette.java': '''package com.shwan.quotaglass;class SystemPalette {int primary;static SystemPalette read(android.content.Context c,boolean dark){if(c.unavailable)return null;SystemPalette p=new SystemPalette();p.primary=c.systemSeed;return p;}}''',
    'com/shwan/quotaglass/PressMotion.java': '''package com.shwan.quotaglass;class PressMotion {static float scale(android.view.View v){return 1.06f;}}''',
    'com/shwan/quotaglass/GlassMaterial.java': '''package com.shwan.quotaglass;class GlassMaterial {static class Surface extends android.graphics.drawable.Drawable {public void draw(android.graphics.Canvas c){}}}''',
    'com/shwan/quotaglass/ColorSourceTest.java': '''package com.shwan.quotaglass;
import android.content.*;import android.graphics.*;import android.graphics.drawable.*;import android.view.accessibility.*;import android.widget.*;
public class ColorSourceTest {
 static int checks;static void check(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 public static void main(String[] args){
  for(float density:new float[]{1,3})for(boolean dynamic:new boolean[]{true,false}) {
   Context c=new Context();c.density=density;ColorPreferences.choosePreset(c.prefs,ColorPreferences.SEEDS[0]);int[] clicks={0};
   ColorSourceRow row=new ColorSourceRow(c,dynamic,()->clicks[0]++);
   RippleDrawable feedback=(RippleDrawable)row.getBackground();
   check(feedback.mask instanceof GradientDrawable,"color feedback must have an explicit bounded mask");
   GradientDrawable mask=(GradientDrawable)feedback.mask;
   check(mask.color==0xffffffff&&mask.radius==Math.round(density*12),"opaque mask uses existing row corner size");
   check(feedback.content==null,"mask adds no permanent row fill");
   check(row.getChildCount()==3&&row.focusable&&row.minHeight==Math.round(density*56),"layout and focus targets remain");
   feedback.setHotspot(71,23);int[] pressed={1};feedback.setState(pressed);
   PressBackground.attach(row);Drawable wrapper=row.getBackground();
   check(wrapper instanceof PressBackground&&((DrawableWrapper)wrapper).getDrawable()==feedback,"production press wrapper owns same ripple");
   int assignments=row.backgroundAssignments,writes=c.prefs.writes;
   for(int frame=0;frame<32;frame++){
    ThemeColors palette=new ThemeColors(c);palette.tint=0xff000000|frame*0x040302;palette.fg=0xff101010+frame;row.palette(palette);
    check(row.getBackground()==wrapper&&feedback.callback==wrapper,"palette frame preserves wrapper identity and callback");
    check(feedback.state==pressed&&feedback.hotspotX==71&&feedback.hotspotY==23,"palette does not restart native state or hotspot");
    check(feedback.color.color==palette.tint&&((TextView)row.getChildAt(1)).color==palette.fg,"theme colors update in place");
   }
   check(row.backgroundAssignments==assignments&&c.prefs.writes==writes,"palette neither replaces background nor writes preferences");
   Canvas canvas=new Canvas();wrapper.draw(canvas);check(canvas.scale==1,"production press draw restores canvas");
   ColorPreferences.chooseDynamic(c.prefs);row.palette(new ThemeColors(c));
   check(row.isSelected()==dynamic,"dynamic selection truthfully bound");
   AccessibilityNodeInfo info=new AccessibilityNodeInfo();row.onInitializeAccessibilityNodeInfo(info);
   check(info.checkable==dynamic&&info.checked==dynamic,"accessibility retains selected and checkable semantics");
   c.unavailable=true;row.palette(new ThemeColors(c));check(row.isSelected()==dynamic,"temporary system palette failure preserves selected intent");
   c.prefs.edit().putInt(ColorPreferences.SOURCE,ColorPreferences.CUSTOM_COLOR).putInt(ColorPreferences.CUSTOM,0xff3485cd).apply();row.palette(new ThemeColors(c));
   check(row.isSelected()!=dynamic,"custom selection truthfully bound");
   check(((TextView)row.getChildAt(2)).getText().toString().equals(dynamic?"":"✓"),"selection cue preserved");
   row.performClick();check(clicks[0]==1,"original action dispatched once");
  }
  System.out.println("PASS "+checks+" production color row/press wrapper mask, identity, theme and action contracts; drawable/framework spies, no Android/GPU rendering");
 }
}''',
}
for name, content in files.items():
    path = stubs / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")
production = root / 'src/com/shwan/quotaglass'
row = production / 'ColorSourceRow.java'
if baseline:
    archive = root.parent / 'deliverables/GPT-Quota-Glass-V0.40.8-source.zip'
    with zipfile.ZipFile(archive) as z:
        row = work / 'baseline/ColorSourceRow.java'
        row.parent.mkdir(parents=True, exist_ok=True)
        row.write_bytes(z.read('GPT-Quota-Glass-V0.40.8/src/com/shwan/quotaglass/ColorSourceRow.java'))
sources = list(stubs.rglob('*.java')) + [row, production/'ColorPreferences.java', production/'PressBackground.java']
classes = work / 'classes'
classes.mkdir(parents=True)
subprocess.run(['java', '-jar', str(root.parent/'toolchain/ecj.jar'), '-source', '8', '-target', '8', '-proc:none', '-d', str(classes), *map(str,sources)], check=True)
result = subprocess.run(['java', '-cp', str(classes), 'com.shwan.quotaglass.ColorSourceTest'], capture_output=True, text=True)
if baseline:
    assert result.returncode != 0 and 'color feedback must have an explicit bounded mask' in result.stderr, result.stdout+result.stderr
    print('BASELINE DEFECT REPRODUCED: actual V0.40.8 color row has no mask; same contract fails before repair.')
else:
    print(result.stdout, end='')
    if result.returncode:
        print(result.stderr, file=sys.stderr, end='')
        raise SystemExit(result.returncode)
