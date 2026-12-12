"""Execute the production shader in Skia; not Android GPU/device verification."""
from pathlib import Path
import re,json
import skia,numpy as np
root=Path(__file__).resolve().parents[1]
s=(root/'src/com/shwan/quotaglass/ChromeScrollView.java').read_text(encoding="utf-8")
part=s[s.index('static final String EDGE_SHADER'):s.index('private final FrameLayout')]
code=''.join(json.loads(x) for x in re.findall(r'"(?:[^"\\]|\\.)*"',part))
effect=skia.RuntimeEffect.MakeForShader(code)
assert effect is not None
w,h=320,500
base=skia.Surface(w,h);c=base.getCanvas();c.clear(skia.ColorTRANSPARENT)
for y in range(0,h,8):
 for x in range(0,w,8):
  c.drawRect(skia.Rect.MakeXYWH(x,y,8,8),skia.Paint(Color=skia.ColorBLACK if (x+y)//8%2 else skia.ColorWHITE))
source=base.makeImageSnapshot();raw=source.toarray(colorType=skia.ColorType.kRGBA_8888_ColorType,alphaType=skia.AlphaType.kPremul_AlphaType)
def render(amount,radius=8):
 b=skia.RuntimeShaderBuilder(effect)
 for k,v in {'band':80.,'amount':float(amount),'radius':float(radius)}.items():b.setUniform(k,v)
 b.setChild('content',source.makeShader(skia.TileMode.kClamp,skia.TileMode.kClamp))
 out=skia.Surface(w,h);out.getCanvas().drawPaint(skia.Paint(Shader=b.makeShader()))
 return out.makeImageSnapshot().toarray(colorType=skia.ColorType.kRGBA_8888_ColorType,alphaType=skia.AlphaType.kPremul_AlphaType)
zero=render(0);full=render(1)
assert np.array_equal(zero,raw),'top must exactly restore'
assert np.array_equal(full[80:],raw[80:]),'reading region must be pixel-identical'
assert full[0,:,3].mean()<20 and full[79,:,3].mean()>250,'soft alpha boundary'
fade_only=render(1,0)
assert not np.array_equal(full[:60],fade_only[:60]),'genuine sampled blur, not only alpha'
for p in [.1,.25,.5,.75,1]:
 a=render(p)
 assert np.array_equal(a[80:],raw[80:])
 assert np.array_equal(a,render(p)),'stop and reverse must map to same frame'
 assert np.all(a[:,:,:3]<=a[:,:,3:4]),'premultiplied alpha'
print('PASS production shader compiles/executes: genuine local blur, unchanged normal content, full top restore, stable intermediate states, alpha bounds.')
