from pathlib import Path
import runpy
runpy.run_path('tests/v04214/generate.py')
p=Path('build/v0420-ui-src/com/shwan/quotaglass/MainActivity.java')
s=p.read_text(encoding="utf-8").replace('class MainActivity extends android.content.Context {', 'class MainActivity extends android.content.Context { boolean analysisReview;')
p.write_text(s, encoding="utf-8")

p=Path('build/v0420-ui-src/android/view/ViewGroup.java')
s=p.read_text(encoding="utf-8").replace('public int getChildCount()', 'public void removeView(View v){children.remove(v);v.parent=null;}public int getChildCount()')
p.write_text(s, encoding="utf-8")

p=Path('build/v0420-ui-src/android/view/View.java');s=p.read_text(encoding="utf-8").replace('VISIBLE=0', 'INVISIBLE=4,VISIBLE=0');p.write_text(s, encoding="utf-8")

p=Path('build/v0420-ui-src/android/widget/TextView.java');s=p.read_text(encoding="utf-8").replace('CharSequence text=', 'public boolean singleLine;public void setSingleLine(boolean b){singleLine=b;}public void setEllipsize(android.text.TextUtils.TruncateAt t){}CharSequence text=').replace('count*fs*1.4', '(singleLine?1:count)*fs*1.4');p.write_text(s, encoding="utf-8")
p=Path('build/v0420-ui-src/android/text/TextUtils.java');p.write_text('package android.text;public final class TextUtils{public enum TruncateAt{END}}', encoding="utf-8")
