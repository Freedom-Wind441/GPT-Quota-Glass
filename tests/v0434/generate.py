from pathlib import Path
import runpy
runpy.run_path('tests/v0433/generate.py')
p=Path('build/v0420-ui-src/com/shwan/quotaglass/UiStyle.java')
s=p.read_text(encoding="utf-8").replace('static Object ripple(android.content.Context c,Object d,int r){return null;}', 'static Object ripple(android.content.Context c,Object d,int r){return new Object();}')
p.write_text(s, encoding="utf-8")

# Run the exact production foreground action methods against minimal color-state substitutes.
p=Path('build/v0420-ui-src/com/shwan/quotaglass/UiStyle.java');s=p.read_text(encoding="utf-8")
prod=Path('src/com/shwan/quotaglass/UiStyle.java').read_text(encoding="utf-8");start=prod.index('    static void textAction(TextView view)');end=prod.index('    static void touch(View v)',start)
s=s.replace('static void textAction(android.widget.TextView v){}','').replace('static void textActionPalette(android.view.View v){}','')
s=s.replace('final class UiStyle {','import android.view.View;import android.widget.TextView;import android.content.res.ColorStateList;final class UiStyle {'+prod[start:end]);p.write_text(s, encoding="utf-8")
p=Path('build/v0420-ui-src/com/shwan/quotaglass/R.java');p.write_text('package com.shwan.quotaglass;public final class R{public static class id{public static int text_action=912;}}', encoding="utf-8")
p=Path('build/v0420-ui-src/android/R.java');p.write_text('package android;public final class R{public static class attr{public static int state_pressed=913,state_focused=914,state_enabled=915;}}', encoding="utf-8")
p=Path('build/v0420-ui-src/android/widget/TextView.java');s=p.read_text(encoding="utf-8").replace('public void setTextColor(int c){color=c;}', 'public android.content.res.ColorStateList textColors=android.content.res.ColorStateList.valueOf(0);public android.content.res.ColorStateList getTextColors(){return textColors;}public void setTextColor(android.content.res.ColorStateList c){textColors=c;color=c.getDefaultColor();}public void setTextColor(int c){color=c;textColors=android.content.res.ColorStateList.valueOf(c);}')
s=s.replace('public float size=16;', 'public void setMinWidth(int n){}public float size=16;');p.write_text(s, encoding="utf-8")
p=Path('build/v0420-ui-src/android/content/res/ColorStateList.java');p.write_text('package android.content.res;public class ColorStateList{public int[][] states;public int[] colors;public ColorStateList(int[][] s,int[] c){states=s;colors=c;}public static ColorStateList valueOf(int c){return new ColorStateList(new int[][]{new int[]{}},new int[]{c});}public int getDefaultColor(){return colors[colors.length-1];}}', encoding="utf-8")

p=Path('build/v0420-ui-src/android/view/View.java');s=p.read_text(encoding="utf-8").replace('Object tag,layout;', 'java.util.Map<Integer,Object> keyedTags=new java.util.HashMap<>();public void setTag(int key,Object value){keyedTags.put(key,value);}public Object getTag(int key){return keyedTags.get(key);}Object tag,layout;');p.write_text(s, encoding="utf-8")

p=Path('build/v0420-ui-src/android/view/Gravity.java');s=p.read_text(encoding="utf-8").replace('public static final int ', 'public static final int CENTER_HORIZONTAL=32,',1);p.write_text(s, encoding="utf-8")

# This fixture exercises analysis/records gestures, not the separate platform picker.
from pathlib import Path
Path('build/v0420-ui-src/com/shwan/quotaglass/PlatformPicker.java').write_text('package com.shwan.quotaglass;public class PlatformPicker extends android.view.View {public PlatformPicker(android.content.Context c){super(c);}}', encoding="utf-8")
