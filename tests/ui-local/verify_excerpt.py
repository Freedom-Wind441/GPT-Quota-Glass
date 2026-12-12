from pathlib import Path
root=Path(__file__).resolve().parents[2]
source=(root/'src/com/shwan/quotaglass/GlassDock.java').read_text(encoding="utf-8")
excerpt=(root/'tests/ui-local/Current.java').read_text(encoding="utf-8")
for name in ['private void animateSelection(', 'void preview(float index){', 'void select(int index){']:
 a=source.index(name);i=source.index('{',a);j=i+1;depth=1
 while depth:
  depth+=(source[j]=='{')-(source[j]=='}');j+=1
 assert source[a:j] in excerpt, 'Stale production excerpt: '+name
assert 'post(() -> animateSelection(from, selected))' not in source
print('PASS current excerpt matches exact production animation methods; no stale constructor post')
