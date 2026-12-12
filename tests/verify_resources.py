"""Reject duplicate translation keys before Android/host JSON parsers can disagree."""
from pathlib import Path
import json
root=Path(__file__).resolve().parents[1]
def unique(pairs):
 out={}
 for key,value in pairs:
  assert key not in out,'Duplicate JSON key: '+key
  out[key]=value
 return out
for path in (root/'assets').glob('*.json'):
 data=json.loads(path.read_text(encoding="utf-8"),object_pairs_hook=unique)
 assert isinstance(data,dict)
 assert all(isinstance(k,str) and isinstance(v,str) for k,v in data.items()),path
 print('PASS resource catalog',path.name,len(data),'unique entries')

templates=root/'assets/ui-templates.txt'
assert templates.is_file(),'Missing anchored translation catalog'
seen=set()
for line in templates.read_text(encoding='utf-8').splitlines():
 value=json.loads(line);source=value['source'];target=value['target']
 assert isinstance(source,list) and isinstance(target,list)
 assert all(part is None or isinstance(part,str) for part in source+target)
 assert 0 < source.count(None) <= 6 and source.count(None)==target.count(None)
 identity=json.dumps(source,ensure_ascii=False);assert identity not in seen;seen.add(identity)
print('PASS anchored templates',len(seen),'complete UTF-8 records')
