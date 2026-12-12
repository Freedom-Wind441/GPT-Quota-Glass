from pathlib import Path
import hashlib,json,sys
root=Path(__file__).resolve().parents[1];base=Path(sys.argv[1]);out=root/'docs/verification-v0380'
paths=sorted({str(x.relative_to(base)) for x in base.rglob('*') if x.is_file() and str(x.relative_to(base)).startswith(('src/','res/','assets/'))}|{str(x.relative_to(root)) for x in root.rglob('*') if x.is_file() and str(x.relative_to(root)).startswith(('src/','res/','assets/'))})
records=[]
for rel in paths:
 a=base/rel;b=root/rel;old=hashlib.sha256(a.read_bytes()).hexdigest() if a.exists() else None;new=hashlib.sha256(b.read_bytes()).hexdigest() if b.exists() else None
 records.append(dict(path=rel,before=old,after=new,changed=old!=new))
changes=[r['path'] for r in records if r['changed']]
allowed={'src/com/shwan/quotaglass/'+n+'.java' for n in ['MainActivity','QueryClient','Surfaces','LiveCapsule','LiveIcon','LiveContent','LivePreview']}|{'assets/ui-en.json'}
assert set(changes)==allowed,(changes,allowed)
old=(base/'src/com/shwan/quotaglass/QueryClient.java').read_text(encoding="utf-8");new=(root/'src/com/shwan/quotaglass/QueryClient.java').read_text(encoding="utf-8")
new=new.replace('LiveCapsule.querying(c);','').replace('LiveCapsule.completed(c);','').replace('{return "账号连接已更改，本次结果已丢弃";}','return "账号连接已更改，本次结果已丢弃";')
assert new==old,'Query logic changed beyond presentation hooks'
old=(base/'src/com/shwan/quotaglass/Surfaces.java').read_text(encoding="utf-8");new=(root/'src/com/shwan/quotaglass/Surfaces.java').read_text(encoding="utf-8")
for method in ['builder','quotaContent']:
 a=next(l for l in old.splitlines() if ' '+method+'(' in l);b=next(l for l in new.splitlines() if ' '+method+'(' in l);assert a==b,'Ordinary notification layout changed'
new_manifest=(root/'AndroidManifest.xml').read_text(encoding="utf-8").replace('versionCode="381"','versionCode="380"').replace('versionName="0.38.0"','versionName="0.37.10"')
assert new_manifest==(base/'AndroidManifest.xml').read_text(encoding="utf-8"),'Manifest permissions/components changed'
(out/'scope.json').write_text(json.dumps({'baseline':'V0.37.10','version':'V0.38.0','files':records,'query_logic_equivalent_after_removing_live_hooks':True,'ordinary_notification_content_builder_identical':True,'manifest_except_version_identical':True},ensure_ascii=False,indent=2)+'\n', encoding="utf-8")
print('PASS production scope: 7 source paths (including new/deleted), translation catalog; all resources unchanged; query equivalence; ordinary content builder; no permission/component change.')
