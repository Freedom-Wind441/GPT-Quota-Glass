"""Compare protected production bytes with the real V0.38.7 git baseline."""
from pathlib import Path
import subprocess,json
r=Path(__file__).resolve().parents[1]
allowed={'BackdropContent.java','GlassDock.java','GlassMaterial.java','GlassText.java','GlassLayout.java','LiquidSlider.java','LiquidSwitch.java','MainActivity.java','ThemeSample.java','UiStyle.java'}
changes=subprocess.check_output(['git','diff','--name-only','baseline-v0387','--','src','res'],cwd=r,text=True).splitlines()
changes+=subprocess.check_output(['git','ls-files','--others','--exclude-standard','--','src','res'],cwd=r,text=True).splitlines()
for name in changes:
 assert name.startswith('src/com/shwan/quotaglass/') and Path(name).name in allowed,('unexpected production delta',name)
for directory in ['core','repository','data']:
 for p in (r/'src/com/shwan/quotaglass'/directory).glob('*.java'):
  old=subprocess.check_output(['git','show','baseline-v0387:'+str(p.relative_to(r))],cwd=r)
  assert p.read_bytes()==old,('changed protected layer',p)
for name in ['GlassMaterial','GlassText','GlassLayout','LiquidSwitch','LiquidSlider','BackdropContent','GlassDock']:
 text=(r/'src/com/shwan/quotaglass'/f'{name}.java').read_text(encoding="utf-8")
 for forbidden in ['QueryClient','Vault.','Surfaces.','putInt(','putFloat(','putBoolean(','putString(','putLong(','https://chatgpt.com','QuotaRepository']:
  assert forbidden not in text,(name,forbidden)
print('PASS exact production delta allowlist, protected core/repository/provider bytes, and rendering side-effect checks. Text/static scope only.')
