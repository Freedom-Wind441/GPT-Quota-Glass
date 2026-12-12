from pathlib import Path
import re
root=Path(__file__).resolve().parents[1]
files=list((root/'src/com/shwan/quotaglass/core').glob('*.java'))
assert files, 'Core missing'
for file in files:
    imports=re.findall(r'^import\s+([^;]+);',file.read_text(encoding="utf-8"),re.M)
    assert all(x.startswith('java.') or x.startswith('com.shwan.quotaglass.core.') for x in imports), (file,imports)
    assert not re.search(r'\b(?:android|org\.json|javax\.net|com\.shwan\.quotaglass\.(?!core\b))\.',file.read_text(encoding="utf-8")),file
print(f'PASS Core dependency boundary: {len(files)} files, Java standard library only')

for layer, allowed in [('repository',('java.','com.shwan.quotaglass.core.','com.shwan.quotaglass.repository.')),('data',('java.','org.json.','com.shwan.quotaglass.core.','com.shwan.quotaglass.data.'))]:
    sources=list((root/'src/com/shwan/quotaglass'/layer).glob('*.java'))
    for file in sources:
        imports=re.findall(r'^import\s+([^;]+);',file.read_text(encoding="utf-8"),re.M)
        assert all(x.startswith(allowed) for x in imports),(file,imports)
        assert 'android.' not in file.read_text(encoding="utf-8"),file
        for ref in re.findall(r'com\.shwan\.quotaglass\.([A-Za-z_]+)',file.read_text(encoding="utf-8")):
            assert ref in ('core',layer),(file,ref)
    print(f'PASS {layer} dependency boundary: {len(sources)} files')

import sys
sys.path.insert(0,str(root/"tools"))
from architecture_roles import verify
verify()
