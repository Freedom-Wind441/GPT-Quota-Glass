from pathlib import Path
import runpy
runpy.run_path('tests/v04210/generate.py')
f=Path('build/v0420-ui-src/com/shwan/quotaglass/MainActivity.java')
s=f.read_text(encoding="utf-8").replace('final class MainActivity', 'final class MainActivity')
s=s.replace(' void primary(', ' int switchedTab=-1; void switchTab(int index){switchedTab=index;} void primary(')
f.write_text(s, encoding="utf-8")
