"""Exercise the production scroll-title updates using recording View stand-ins."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parents[2]
source = (root / 'src/com/shwan/quotaglass/ChromeScrollView.java').read_text(encoding="utf-8")
activity = source_text(root / 'src/com/shwan/quotaglass/MainActivity.java')
if 'ChromeScrollView.owner(page).bindTitle(title);' not in activity or 'analysisTitle' in source:
    sys.exit('FAIL: analysis title must use the same binding and rendering as Settings')
start = source.index('    private float titleProgress()')
end = source.index('    // The ordinary glass source', start)
production = source[start:source.index('\n    @Override', start)] + source[source.index('    private float edgeAmount()'):end]
java = '''
package com.shwan.quotaglass;
final class ScrollTitleTest {
    static class View { static final int VISIBLE=0, INVISIBLE=4, GONE=8; }
    static class FrameLayout {
        static class LayoutParams { int leftMargin, rightMargin, height; }
    }
    static class TextView {
        final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams();
        int visibility, width, height=44, top=20;
        float alpha, translationY, blur;
        boolean clickable;
        int getHeight(){ return height; }
        int getTop(){ return top; }
        int getMeasuredHeight(){ return height; }
        int getMeasuredWidth(){ return width; }
        int getMaxWidth(){ return width; }
        void setMaxWidth(int value){ width=value; }
        void setVisibility(int value){ visibility=value; }
        void setClickable(boolean value){ clickable=value; }
        void setAlpha(float value){ alpha=value; }
        void setRenderEffect(Float effect){ blur=effect==null ? 0 : effect; }
        int getCurrentTextColor(){ return 0; }
        void setTextColor(int value){}
        void setTranslationY(float value){ translationY=value; }
        FrameLayout.LayoutParams getLayoutParams(){ return params; }
        void setLayoutParams(FrameLayout.LayoutParams value){}
    }
    static class SystemTextMetrics { static int lineHeight(TextView v){ return 24; } }
    static class Shader { enum TileMode { CLAMP } }
    static class RenderEffect {
        static Float createBlurEffect(float x,float y,Shader.TileMode t){ return x; }
    }
    static class InteractionMotion { static boolean on; static boolean enabled(){ return on; } }
    static class Scene { void invalidate(){} }
    final TextView compactTitle = new TextView();
    final Scene scene = new Scene();
    TextView largeTitle, back;
    float band, core;
    int y;
    int getScrollY(){ return y; }
    int getWidth(){ return 360; }
    int dp(float n){ return Math.round(n); }
    float navHeight(){ return 56; }
    PRODUCTION
    static void check(boolean condition,String message){
        if(!condition) throw new AssertionError(message);
    }
    public static void main(String[] args){
        for (boolean motion : new boolean[]{true, false}) {
            InteractionMotion.on=motion;
            ScrollTitleTest page=new ScrollTitleTest();
            page.updateChrome();
            check(page.compactTitle.visibility==View.GONE && !page.compactTitle.clickable,
                    "untitled surfaces leave no header hit target");
            page.largeTitle=new TextView();
            float previousLarge=1, previousSmall=0;
            for (int offset=0; offset<=44; offset++) {
                page.y=offset;
                page.updateChrome();
                check(page.largeTitle.alpha<=previousLarge && page.compactTitle.alpha>=previousSmall,
                        "shared crossfade follows scroll position");
                check(page.compactTitle.translationY==offset, "compact title pins to the viewport");
                previousLarge=page.largeTitle.alpha;
                previousSmall=page.compactTitle.alpha;
            }
            check(page.largeTitle.alpha==0 && page.compactTitle.visibility==View.VISIBLE
                    && page.compactTitle.alpha==1 && page.compactTitle.blur==0 && page.edgeAmount()==1,
                    "collapsed title is clear with full content mask");
            page.y=30;
            page.updateChrome();
            check(page.compactTitle.alpha>0 && page.compactTitle.alpha<1
                    && (page.compactTitle.blur>0)==motion, "blur follows motion settings");
            page.y=12;
            page.updateChrome();
            check(page.compactTitle.visibility==View.INVISIBLE && page.edgeAmount()>0
                    && page.edgeAmount()<1, "reverse scroll restores large title and partial mask");
            page.y=0;
            page.updateChrome();
            check(page.largeTitle.alpha==1 && page.compactTitle.visibility==View.INVISIBLE
                    && !page.compactTitle.clickable && page.edgeAmount()==0, "expanded title at top");
        }
        System.out.println("PASS shared title fade, blur policy, pinning, reverse scroll and mask");
    }
}
'''.replace('PRODUCTION', production)
out = root / 'build/v0477-scroll-title'
out.mkdir(parents=True, exist_ok=True)
(out / 'ScrollTitleTest.java').write_text(java, encoding="utf-8")
subprocess.run(['java', 'com.sun.tools.javac.Main', '-d', str(out), str(out / 'ScrollTitleTest.java'),
                str(root / 'src/com/shwan/quotaglass/ScrollChromePolicy.java')], check=True)
sys.exit(subprocess.run(['java', '-cp', str(out), 'com.shwan.quotaglass.ScrollTitleTest']).returncode)
