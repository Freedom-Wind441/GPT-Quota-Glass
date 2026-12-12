from pathlib import Path
import runpy
runpy.run_path('tests/v0420-host/generate.py')
r=Path('build/v0420-ui-src')
f=r/'com/shwan/quotaglass/MainActivity.java';s=f.read_text(encoding="utf-8").replace('class MainActivity extends android.content.Context {','class MainActivity extends android.content.Context {\n AnalysisReadingState analysisReading = new AnalysisReadingState();');f.write_text(s, encoding="utf-8")
f=r/'android/view/View.java';s=f.read_text(encoding="utf-8");f.write_text(s, encoding="utf-8")
f=r/'android/view/View.java';s=f.read_text(encoding="utf-8").replace('public boolean post(Runnable r)', 'public void removeCallbacks(Runnable r){posts.removeIf(x->x==r);}final ViewTreeObserver observer=new ViewTreeObserver();public ViewTreeObserver getViewTreeObserver(){return observer;}public boolean post(Runnable r)');f.write_text(s, encoding="utf-8")
f=r/'android/view/ViewTreeObserver.java';f.write_text('''package android.view;import java.util.*;public class ViewTreeObserver {public interface OnScrollChangedListener{void onScrollChanged();}public final List<OnScrollChangedListener> listeners=new ArrayList<>();public boolean isAlive(){return true;}public void addOnScrollChangedListener(OnScrollChangedListener l){listeners.add(l);}public void removeOnScrollChangedListener(OnScrollChangedListener l){listeners.remove(l);}public void fire(){for(OnScrollChangedListener l:new ArrayList<>(listeners))l.onScrollChanged();}}''', encoding="utf-8")
f=r/'android/widget/ScrollView.java';s=f.read_text(encoding="utf-8").replace('public void setFillViewport', 'int y;public int getScrollY(){return y;}public void scrollTo(int x,int next){y=next;getViewTreeObserver().fire();}public void setFillViewport');f.write_text(s, encoding="utf-8")
f=r/'android/os/Looper.java';f.parent.mkdir(exist_ok=True);f.write_text('package android.os;public class Looper{public static Looper getMainLooper(){return new Looper();}}', encoding="utf-8")
f=r/'android/os/Handler.java';f.write_text('package android.os;public class Handler{public Handler(Looper l){}public boolean post(Runnable r){android.view.View.posts.add(r);return true;}public void removeCallbacks(Runnable r){android.view.View.posts.removeIf(x->x==r);}}', encoding="utf-8")

f=r/'android/view/ViewParent.java';s=f.read_text(encoding="utf-8").replace('interface ViewParent {','interface ViewParent {default ViewParent getParent(){return null;}');f.write_text(s, encoding="utf-8")
