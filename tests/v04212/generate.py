from pathlib import Path
import runpy
runpy.run_path('tests/v04211/generate.py')
root = Path('build/v0420-ui-src')
p = root / 'android/view/View.java'
s = p.read_text(encoding="utf-8").replace('public class View implements ViewParent {', 'public class View implements ViewParent {public static final int ACCESSIBILITY_LIVE_REGION_POLITE=1;public int liveRegion;public void setAccessibilityLiveRegion(int v){liveRegion=v;}')
p.write_text(s, encoding="utf-8")
files = {
'android/text/Spanned.java': 'package android.text;public interface Spanned extends CharSequence {int SPAN_EXCLUSIVE_EXCLUSIVE=33;}',
'android/text/SpannableStringBuilder.java': '''package android.text;public class SpannableStringBuilder implements Spanned {final StringBuilder s=new StringBuilder();public SpannableStringBuilder append(CharSequence text){s.append(text);return this;}public final java.util.List<int[]> colors=new java.util.ArrayList<>();public void setSpan(Object span,int start,int end,int flags){if(start<0||end>s.length()||end<start)throw new AssertionError("invalid span");if(span instanceof android.text.style.ForegroundColorSpan)colors.add(new int[]{start,end,((android.text.style.ForegroundColorSpan)span).color});}public int length(){return s.length();}public char charAt(int i){return s.charAt(i);}public CharSequence subSequence(int a,int b){return s.substring(a,b);}public String toString(){return s.toString();}}''',
'android/text/style/ForegroundColorSpan.java': 'package android.text.style;public class ForegroundColorSpan {public final int color;public ForegroundColorSpan(int c){color=c;}}',
}
for name,text in files.items():
 p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text, encoding="utf-8")
