from pathlib import Path
from itertools import product
import re
r=Path(__file__).resolve().parents[1]
def lum(rgb):
 c=[v/255 for v in rgb];c=[v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4 for v in c];return sum(a*b for a,b in zip(c,[.2126,.7152,.0722]))
def cr(a,b):x,y=sorted([lum(a),lum(b)]);return (y+.05)/(x+.05)
# Independent numeric oracle of the appearance formula, evaluated over theme RGB cube.
worst=100;cases=0
for seed in product([0,64,128,192,255],repeat=3):
 for material,alpha in enumerate([164,184,210]):
  tint=.07 if material==1 else .035
  rgb=[int(a*(1-tint)+b*tint+.5) for a,b in zip([245,248,252],seed)]
  for wall in [0,255]:
   bg=[int(v*alpha/255+wall*(1-alpha/255)+.5) for v in rgb]
   for fg in [[16,23,34],[24,32,43]]:
    ratio=cr(fg,bg);worst=min(worst,ratio);assert ratio>=4.5,(seed,material,wall,ratio);cases+=1
# SRC_IN tint multiplies drawable alpha. Base must be fully opaque so it is applied once.
assert '#FFFFFFFF' in (r/'res/drawable/widget_surface.xml').read_text(encoding="utf-8")
s=(r/'src/com/shwan/quotaglass/WidgetAppearance.java').read_text(encoding="utf-8")
compact=re.sub(r'\s+','',s)
assert '210' in compact and '184:164' in compact and '.07f:.035f' in compact
art=(r/'src/com/shwan/quotaglass/WidgetArt.java').read_text(encoding="utf-8");assert 'Bitmap.Config.ARGB_8888,false' in re.sub(r'\s+','',art)
assert 'RenderEffect' not in art and 'drawText' not in art
print('PASS',cases,'theme/material/black-white extrema; minimum foreground contrast',round(worst,2),'(numeric compositing, not device screenshot)')
