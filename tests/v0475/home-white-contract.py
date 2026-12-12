import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
root=Path(__file__).resolve().parents[2]
main=source_text(root/'src/com/shwan/quotaglass/MainActivity.java')
style=(root/'src/com/shwan/quotaglass/UiStyle.java').read_text(encoding="utf-8")
material=(root/'src/com/shwan/quotaglass/GlassMaterial.java').read_text(encoding="utf-8")
assert main.count('GlassMaterial.Role.HOME_BUTTON') == 2
assert 'homePrimary(actions' in main
assert 'Color.WHITE' in main
assert 'whiteOnTheme' in style and 'Role.HOME_BUTTON' in material
assert 'int analysisMode = 1' in main and 'int accountSection = 1' in main
assert 'Work / Codex · 剩余额度' not in main
print('PASS home controls use colored glass with white text, and daily default remains (source contract)')
