from pathlib import Path
import runpy
runpy.run_path('tests/v04213/generate.py')
p=Path('build/v0420-ui-src/com/shwan/quotaglass/UiStyle.java');s=p.read_text(encoding="utf-8").replace('static int mode(', 'static int numericMode=-1;static int fontMode(android.content.Context c){return Store.p(c).getInt("font_mode",0);}static android.graphics.Typeface typeface(android.content.Context c,int mode,boolean bold){numericMode=mode;return typeface(c,bold);}static int mode(');p.write_text(s, encoding="utf-8")
