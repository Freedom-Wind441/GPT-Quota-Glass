from pathlib import Path
import runpy
runpy.run_path('tests/v0430/generate.py')
p=Path('build/v0420-ui-src/com/shwan/quotaglass/MainActivity.java')
s=p.read_text(encoding="utf-8").replace('class MainActivity extends android.content.Context {','class MainActivity extends android.content.Context { String appVersion(){return "V0.43.2";}')
p.write_text(s, encoding="utf-8")
