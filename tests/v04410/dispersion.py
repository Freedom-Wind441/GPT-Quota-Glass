from pathlib import Path
import json, re
import numpy as np
import skia
s=(Path(__file__).resolve().parents[2]/'src/com/shwan/quotaglass/GlassMaterial.java').read_text(encoding="utf-8")
fragment=s.split('static final String LENS =',1)[1].split('private final View owner',1)[0]
code=''.join(json.loads(x) for x in re.findall(r'"(?:[^"\\]|\\.)*"',fragment))
effect=skia.RuntimeEffect.MakeForShader(code)
assert effect
w,h,pad=200,120,32
W,H=w+pad*2,h+pad*2
a=np.zeros((H,W,4),dtype=np.uint8)
y,x=np.mgrid[0:H,0:W]; gray=((x*3+y*3)%256).astype(np.uint8)
a[:,:,:3]=gray[:,:,None];a[:,:,3]=255
img=skia.Image.fromarray(a,colorType=skia.ColorType.kRGBA_8888_ColorType)
def render(disp,scene=img):
 b=skia.RuntimeShaderBuilder(effect)
 for k,v in {'size':[float(w),float(h)],'margin':float(pad),'radius':24.,'width':15.,'amount':16.,'depth':.12,'dispersion':disp}.items(): b.setUniform(k,v)
 b.setChild('content',scene.makeShader(skia.TileMode.kClamp,skia.TileMode.kClamp))
 out=skia.Surface(W,H);out.getCanvas().drawPaint(skia.Paint(Shader=b.makeShader()));return out.makeImageSnapshot().toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)
zero=render(0.0); color=render(.30)
for name,pt in [('left',(pad+h//2,pad+2)),('top',(pad+2,pad+w//2))]:
 y,x=pt; delta=np.abs(color[y,x,:3].astype(int)-zero[y,x,:3].astype(int)); print(name,delta.tolist()); assert delta.max()>=1, name+' midpoint lacks chromatic separation'
assert np.array_equal(color[pad+h//2,pad+w//2],zero[pad+h//2,pad+w//2]),'center changes'
assert (color[:,:,3]==255).all(),'alpha changed'
flat=np.full((H,W,4),180,dtype=np.uint8);flat[:,:,3]=255
flat_img=skia.Image.fromarray(flat,colorType=skia.ColorType.kRGBA_8888_ColorType)
flat_color=render(.3,flat_img)
assert np.max(np.ptp(flat_color[:,:,:3].astype(int),axis=2)) <= 1,'uniform backdrop produces false rainbow'
assert (flat_color[:,:,3]==255).all(),'uniform backdrop opacity changed'
print('PASS axis edges react to dispersion; center and alpha remain stable (Skia CPU)')
