"""Byte-level protection against delivered V17, plus the parent clipping regression witness."""
from pathlib import Path
import hashlib,zipfile,json,difflib
root=Path(__file__).resolve().parents[1];out=root/'docs/dock-v03818'
archive=root.parent/'deliverables/GPT-Quota-Glass-V0.38.17-source.zip'
assert hashlib.sha256(archive.read_bytes()).hexdigest()=='364dc6ba1098a7eee340226443e50d60e9a180982cf48ffd9d534746bbb283cd'
with zipfile.ZipFile(archive) as z:base={n.split('/',1)[1]:z.read(n) for n in z.namelist() if '/' in n and not n.endswith('/')}
paths={n for n in base if n.startswith(('src/','res/','assets/'))}
allowed={'src/com/shwan/quotaglass/GlassMaterial.java','src/com/shwan/quotaglass/GlassDock.java','src/com/shwan/quotaglass/MainActivity.java'}
added={'src/com/shwan/quotaglass/DockSpring.java'}
changed={n for n in paths if base[n]!=(root/n).read_bytes()}
assert changed==allowed,changed
actual={str(p.relative_to(root)) for folder in ['src','res','assets'] for p in (root/folder).rglob('*') if p.is_file()}
assert actual==paths|added
main='src/com/shwan/quotaglass/MainActivity.java'
wrapper='FrameLayout dockLayer=new FrameLayout(this);boolean liquidDock=UiStyle.mode(uiContext())==0;dockLayer.setClipChildren(!liquidDock);dockLayer.setClipToPadding(!liquidDock);dockLayer.addView(dock,floating);layer.addView(dockLayer,new FrameLayout.LayoutParams(-1,-1));'
assert (root/main).read_bytes().replace(wrapper.encode(),b'layer.addView(dock,floating);')==base[main].replace(b'0.38.17',b'0.38.18')
assert (root/'AndroidManifest.xml').read_bytes()==base['AndroidManifest.xml'].replace(b'0.38.17',b'0.38.18').replace(b'versionCode="398"',b'versionCode="399"')
assert (root/'build.sh').read_bytes()==base['build.sh'].replace(b'0.38.17',b'0.38.18')
def method(source,marker):
 start=source.index(marker);brace=source.index('{',start);n=1;i=brace+1
 while n:
  if source[i]=='{':n+=1
  if source[i]=='}':n-=1
  i+=1
 return source[start:i]
glass='src/com/shwan/quotaglass/GlassMaterial.java';old=base[glass].decode();new=(root/glass).read_text(encoding="utf-8")
for name in ['void palette(','void paletteSilent(','void state(','void touch(','void press(','void observe(','public boolean onPreDraw(','private BackdropContent source(','static void attach(','void dispose(','static float opacity(','private int liquidButtonFill(','private boolean buttonReadable(']:
 assert method(old,name)==method(new,name),name
for shader in ['LENS','HIGHLIGHT']:
 def string(s):
  start=s.index('static final String '+shader);end=s.index(';',s.index('";',start))+1
  return s[start:end]
 assert string(old)==string(new)
dock='src/com/shwan/quotaglass/GlassDock.java';old=base[dock].decode();new=(root/dock).read_text(encoding="utf-8")
for marker in ['void select(','private void refreshLabels(','private void animateSelection(','public boolean onInterceptTouchEvent(','public boolean onTouchEvent(','public boolean performClick(']:
 assert method(old,marker)==method(new,marker),marker
assert 'item.setOnClickListener(v -> listener.select(index));' in new
# Independent clipping model uses Android's documented child bounds semantics.
# Actual rest/pressed geometry comes from the complete production Dock host test.
cases=0;witnesses=0
for density in [1,1.5,2,2.625,3,4]:
 for width in [214,280,328]:
  for height in [68,80]:
   for slot in [0,1,2,3]:
    pad=round(7*density);inset=round(2*density);w=round(width*density);h=round(height*density)
    cell=(w-2*pad)/4;cx=pad+(slot+.5)*cell;hw=(cell-2*inset)/2;hh=(h-2*pad-2*inset)/2
    # Upper guard includes interrupted spring overshoot, pressure flex and shadow.
    factor=1+(78/56-1)*1.12;flex=.6*density;shadow=density
    l=cx-hw*factor-flex;t=h/2-hh*factor-flex;r=cx+hw*factor+flex;b=h/2+hh*factor+flex+shadow
    witnesses+=l<0 or r>w or t<0 or b>h
    # Unchanged screen placement: >=20dp side margin, 12dp bottom margin.
    assert l>=-20*density and r<=w+20*density
    assert b<=h+12*density
    assert t>=-12*density # viewport has ample height above Dock
    cases+=1
record={'baseline':'V0.38.17/398','candidate':'V0.38.18/399','changed':sorted(changed),'added':sorted(added),'protected_src_res_assets':len(paths)-len(changed),'main_only_version_and_dock_overflow_host':True,'unchanged_lens_shader_and_non_dock_policy':True,'unchanged_navigation_callbacks':True,'clipping_model_cases':cases,'old_parent_bounds_overflow_witnesses':witnesses,'note':'Model and static assembly proof; not Android GPU/device execution.'}
(out/'SCOPE.json').write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n', encoding="utf-8")
diff=[]
for n in sorted(changed|added|{'AndroidManifest.xml','build.sh'}):
 diff+=difflib.unified_diff(base.get(n,b'').decode().splitlines(True),(root/n).read_text(encoding="utf-8").splitlines(True),fromfile='V17/'+n,tofile='V18/'+n)
(out/'production.diff').write_text(''.join(diff), encoding="utf-8")
print('PASS',json.dumps(record,ensure_ascii=False))

