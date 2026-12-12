"""Independent byte/scope review against the delivered V16 source archive."""
from pathlib import Path
import json,zipfile,hashlib,difflib
root=Path(__file__).resolve().parents[1];out=root/'docs/glass-v03817'
archive=root.parent/'deliverables/GPT-Quota-Glass-V0.38.16-source.zip'
assert hashlib.sha256(archive.read_bytes()).hexdigest()=='d2a657d701127c44e3b3aac4dd6fab1d316716efa01c37301ad5114f232f6e1b'
with zipfile.ZipFile(archive) as z:baseline={n.split('/',1)[1]:z.read(n) for n in z.namelist() if '/' in n and not n.endswith('/')}
paths=[n for n in baseline if n.startswith(('src/','res/','assets/'))]
changed=[n for n in paths if baseline[n]!=(root/n).read_bytes()]
allowed={'src/com/shwan/quotaglass/GlassMaterial.java','src/com/shwan/quotaglass/GlassDock.java','src/com/shwan/quotaglass/DockAppearance.java','src/com/shwan/quotaglass/MainActivity.java'}
assert set(changed)==allowed,changed
assert {str(p.relative_to(root)) for folder in ['src','res','assets'] for p in (root/folder).rglob('*') if p.is_file()}==set(paths)
main='src/com/shwan/quotaglass/MainActivity.java';assert baseline[main].replace(b'0.38.16',b'0.38.17')==(root/main).read_bytes().replace(b'dock.currentTabPage(section<0);',b'')
assert baseline['AndroidManifest.xml'].replace(b'0.38.16',b'0.38.17').replace(b'versionCode="397"',b'versionCode="398"')==(root/'AndroidManifest.xml').read_bytes()
assert baseline['build.sh'].replace(b'0.38.16',b'0.38.17')==(root/'build.sh').read_bytes()
def method(source,marker):
 start=source.index(marker);brace=source.index('{',start);n=1;i=brace+1
 while n:
  if source[i]=='{':n+=1
  if source[i]=='}':n-=1
  i+=1
 return source[start:i]
glass='src/com/shwan/quotaglass/GlassMaterial.java';old=baseline[glass].decode();new=(root/glass).read_text(encoding="utf-8")
for name in ['void palette(','void paletteSilent(','void state(','void touch(','void press(','void observe(','public boolean onPreDraw(','void release(','private BackdropContent source(','static void attach(','void dispose(']:
 assert method(old,name)==method(new,name),name
assert 'item.setOnClickListener(v -> listener.select(index));' in (root/'src/com/shwan/quotaglass/GlassDock.java').read_text(encoding="utf-8")
record=dict(baseline='0.38.16/397',candidate='0.38.17/398',changed=changed+['AndroidManifest.xml','build.sh'],production_implementation=['GlassMaterial.java','GlassDock.java','DockAppearance.java','MainActivity.java (one UI-state flag)'],main_activity_only_version_and_current_tab_page_flag=True,other_src_res_assets_identical=len(paths)-len(changed),sampling_source_and_lifecycle_callbacks_identical=True,no_new_production_files=True,sha256={n:hashlib.sha256((root/n).read_bytes()).hexdigest() for n in changed})
(out/'SCOPE.json').write_text(json.dumps(record,indent=2)+'\n', encoding="utf-8")
diff=[]
for n in changed+['AndroidManifest.xml','build.sh']:
 diff.extend(difflib.unified_diff(baseline[n].decode().splitlines(True),(root/n).read_text(encoding="utf-8").splitlines(True),fromfile='V16/'+n,tofile='V17/'+n))
(out/'production.diff').write_text(''.join(diff), encoding="utf-8")
print('PASS protected scope:',record['other_src_res_assets_identical'],'production files unchanged; 3 Presentation implementations + one UI-state flag and version text, no business/resources/permissions/layout change')
