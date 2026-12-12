from pathlib import Path
import runpy
runpy.run_path('tests/v0427/generate.py')
f=Path('build/v0420-ui-src/com/shwan/quotaglass/MainActivity.java')
s=f.read_text(encoding="utf-8").replace('boolean paging,current=true;', 'boolean presentationActive=true,paging,current=true;')
f.write_text(s, encoding="utf-8")
