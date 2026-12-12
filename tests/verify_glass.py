"""Production lens pixels in Skia CPU. This is not an Android application screenshot."""
from pathlib import Path
import re,json,skia,numpy as np
root=Path(__file__).resolve().parents[1]
s=(root/'src/com/shwan/quotaglass/GlassMaterial.java').read_text(encoding="utf-8")
fragment=s.split('static final String LENS =',1)[1].split('private final View owner',1)[0]
code=''.join(json.loads(x) for x in re.findall(r'"(?:[^"\\]|\\.)*"',fragment))
effect=skia.RuntimeEffect.MakeForShader(code)
assert effect
count=0
for density in [1,1.5,2,2.625,3,4]:
 for W,H,R in [(328,68,34),(52,32,16),(180,260,22),(280,48,24),(64,28,14)]:
  w,h=int(W*density),int(H*density);pad=int(36*density);r=R*density
  surf=skia.Surface(w+2*pad,h+2*pad);c=surf.getCanvas()
  c.clear(skia.ColorWHITE)
  for x in range(0,w+2*pad,11):c.drawRect(skia.Rect.MakeXYWH(x,0,4,h+2*pad),skia.Paint(Color=skia.ColorBLUE))
  for y in range(0,h+2*pad,13):c.drawRect(skia.Rect.MakeXYWH(0,y,w+2*pad,3),skia.Paint(Color=skia.ColorRED))
  image=surf.makeImageSnapshot();source=image.toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)
  for pressed in [0,1]:
   for amount in [0,min(H*.3,12)*density*(1+.12*pressed)]:
    builder=skia.RuntimeShaderBuilder(effect)
    for key,value in {'size':[float(w),float(h)],'margin':float(pad),'radius':float(r),'width':min(r,10*density),'amount':amount}.items():builder.setUniform(key,value)
    builder.setChild('content',image.makeShader(skia.TileMode.kClamp,skia.TileMode.kClamp))
    out=skia.Surface(w+2*pad,h+2*pad);out.getCanvas().drawPaint(skia.Paint(Shader=builder.makeShader()))
    pixels=out.makeImageSnapshot().toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)
    center=(pad+h//2,pad+w//2)
    assert np.array_equal(pixels[center],source[center]),(W,H,'center must be stable')
    assert pixels[pad:pad+h,pad:pad+w,3].min()==255
    if amount==0:assert np.array_equal(pixels,source)
    # Fresh child input must replace the result, never retain an old scene.
    builder.setChild('content',skia.Shaders.Color(skia.ColorGREEN))
    out.getCanvas().drawPaint(skia.Paint(Shader=builder.makeShader()))
    changed=out.makeImageSnapshot().toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)
    assert changed[center][1]>250 and changed[center][0]<2
    count+=1
print('PASS production lens compilation/pixels:',count,'density/shape/press/displacement/fresh-input cases; Skia CPU only')
