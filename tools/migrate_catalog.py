from pathlib import Path
import json,re
root=Path(__file__).resolve().parents[1];path=root/'assets/ui-en.json';catalog=json.loads(path.read_text(encoding='utf-8'));keys=sorted(catalog,key=len,reverse=True)
def translate(value):
 if value in catalog:return catalog[value]
 for key in keys:value=value.replace(key,catalog[key])
 return value.translate(str.maketrans({'：':': ','，':', ','。':'.','（':' (','）':')'}))
def chinese(value):return bool(re.search('[\u4e00-\u9fff]',value))
source=json.loads((root/'build/catalog-input.json').read_text(encoding='utf-8'))
for literal in source['literals']:
 if chinese(literal)and literal not in catalog:
  value=translate(literal)
  if not chinese(value):catalog[literal]=value
catalog.update({'查询失败，请重试':'Query failed. Try again.','至少12位密码，恢复时需要输入':'At least 12 characters; required to restore','密码至少12位':'Use at least 12 characters'})
production='\n'.join(p.read_text(encoding='utf-8') for p in (root/'src').rglob('*.java'))
for key in list(catalog):
 if re.search('不代表|测试请求|尚未验证|已验证',key)and key not in production:del catalog[key]
path.write_text(json.dumps(catalog,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
rows=[];seen=set()
for row in source['templates']+[['本周 · ',None],['',None,'分钟'],['',None,'秒'],['',None,' 分钟前'],['',None,' 小时前'],['',None,' · 最后一次记录']]:
 if not any(chinese(value)for value in row if value is not None):continue
 target=[translate(value)if value is not None else None for value in row]
 if any(chinese(value)for value in target if value is not None):continue
 key=json.dumps(row,ensure_ascii=False)
 if key in seen:continue
 seen.add(key);rows.append({'source':row,'target':target})
rows.sort(key=lambda value:sum(len(part)for part in value['source']if part),reverse=True)
(root/'assets/ui-templates.txt').write_text('\n'.join(json.dumps(row,ensure_ascii=False)for row in rows)+'\n',encoding='utf-8')
print('Exact catalog entries:',len(catalog),'anchored templates:',len(rows))
