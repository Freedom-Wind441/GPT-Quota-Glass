from pathlib import Path
import runpy
runpy.run_path('tests/v04212/generate.py')
r = Path('build/v0420-ui-src')
p = r/'android/view/View.java'
s = p.read_text(encoding="utf-8").replace('public void invalidate(){}', 'public void invalidate(){}public void requestLayout(){}')
s = s.replace('public void getLocationOnScreen(int[] p)', 'public void getLocationInWindow(int[] p){p[0]=originX;p[1]=originY;}public void getLocationOnScreen(int[] p)')
p.write_text(s, encoding="utf-8")
p = r/'android/view/ViewTreeObserver.java'
s=p.read_text(encoding="utf-8").replace('public class ViewTreeObserver {', '''public class ViewTreeObserver {public interface OnPreDrawListener{boolean onPreDraw();}public final List<OnPreDrawListener> preDraw=new ArrayList<>();public void addOnPreDrawListener(OnPreDrawListener l){preDraw.add(l);}public void removeOnPreDrawListener(OnPreDrawListener l){preDraw.remove(l);}public void draw(){for(OnPreDrawListener l:new ArrayList<>(preDraw))l.onPreDraw();}''');p.write_text(s, encoding="utf-8")
p=r/'android/util/DisplayMetrics.java';p.write_text(p.read_text(encoding="utf-8").replace('public float density', 'public int heightPixels=800;public float density'), encoding="utf-8")
p=r/'android/view/Gravity.java';p.write_text(p.read_text(encoding="utf-8").replace('END=8','TOP=16,END=8'), encoding="utf-8")
p=r/'android/widget/TextView.java';p.write_text(p.read_text(encoding="utf-8").replace('public CharSequence getText()', 'public void setFontFeatureSettings(String s){}public CharSequence getText()'), encoding="utf-8")
print('Generated explicit framework fixtures with pre-draw and window-position controls')
