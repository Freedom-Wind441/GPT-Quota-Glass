import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import re
root=Path(__file__).resolve().parents[2]
main=source_text(root/'src/com/shwan/quotaglass/MainActivity.java')
material=(root/'src/com/shwan/quotaglass/GlassMaterial.java').read_text(encoding="utf-8")
def method(source, signature):
    start=source.index(signature); begin=source.index('{',start); depth=1; i=begin+1
    while depth:
        if source[i]=='{': depth+=1
        elif source[i]=='}': depth-=1
        i+=1
    return source[begin:i]
assert re.search(r'int\s+analysisMode\s*=\s*1\b',main)
assert re.search(r'int\s+accountSection\s*=\s*1\b',main)
assert 'state.getInt("analysisMode", 1)' in main and 'state.getInt("accountSection", 1)' in main
overview=method(main,'void overview()')
claude=method(main,'void claudeOverview()')
chooser=method(main,'void homePlatformChooser()')
assert 'Work / Codex · 剩余额度' not in overview
assert 'Claude · 已用额度' not in claude
assert 'homePrimary(actions' in overview and 'homePrimary(actions' in claude
assert 'Role.HOME_BUTTON' in chooser and 'Role.HOME_BUTTON' in method(main,'void homePrimary(')
assert 'Role.HOME_BUTTON' in material
assert 'putInt("analysisMode", analysisMode)' in main and 'putInt("accountSection", accountSection)' in main
print('PASS daily default and restored choices; home-only buttons and removed subtitles (source contract)')
