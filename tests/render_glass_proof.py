"""Render exact production lens AGSL on moving test content. NOT an Android UI recording."""
from pathlib import Path
import re,json,skia,numpy as np,subprocess,math
root=Path(__file__).resolve().parents[1]
s=(root/'src/com/shwan/quotaglass/GlassMaterial.java').read_text(encoding="utf-8")
fragment=s.split('static final String LENS =',1)[1].split('private final View owner',1)[0]
code=''.join(json.loads(x) for x in re.findall(r'"(?:[^"\\]|\\.)*"',fragment))
effect=skia.RuntimeEffect.MakeForShader(code)
outdir=root/'docs/glass-v0388';W,H=720,480
encoder=subprocess.Popen(['ffmpeg','-loglevel','error','-y','-f','rawvideo','-pixel_format','rgba','-video_size',f'{W}x{H}','-framerate','30','-i','-','-c:v','libx264','-pix_fmt','yuv420p',str(outdir/'skia-lens-moving-source.mp4')],stdin=subprocess.PIPE)
font=skia.Font(skia.Typeface.MakeFromName('sans-serif',skia.FontStyle()),16)
for frame in range(120):
 t=frame/119;dark=frame>=60;bg=0xff08080a if dark else 0xffffffff
 source=skia.Surface(W,H);c=source.getCanvas();c.clear(bg)
 for i in range(20):
  y=(i*48-frame*3)%700-110
  color=[0xff007aff,0xffdf634c,0xff267a65,0xff8758d1][i%4]
  c.drawRoundRect(skia.Rect.MakeXYWH(30,y,660,22),8,8,skia.Paint(Color=color))
  c.drawString('Live source text + fine lines',55,y+17,font,skia.Paint(Color=skia.ColorWHITE))
 image=source.makeImageSnapshot();target=skia.Surface(W,H);c=target.getCanvas();c.drawImage(image,0,0)
 def glass(x,y,w,h,r,rim,amount,veil):
  builder=skia.RuntimeShaderBuilder(effect)
  for name,v in {'size':[float(w),float(h)],'margin':0.,'radius':float(r),'width':float(rim),'amount':float(amount)}.items():builder.setUniform(name,v)
  builder.setChild('content',image.makeShader(skia.TileMode.kClamp,skia.TileMode.kClamp,skia.SamplingOptions(skia.FilterMode.kLinear),skia.Matrix.Translate(-x,-y)))
  c.save();c.translate(x,y);path=skia.Path();path.addRoundRect(skia.Rect.MakeWH(w,h),r,r);c.clipPath(path,True)
  c.drawPaint(skia.Paint(Shader=builder.makeShader()))
  colour=0xff19191c if dark else 0xfff7f8fa
  p=skia.Paint(Color=colour);p.setAlphaf(veil);c.drawRoundRect(skia.Rect.MakeWH(w,h),r,r,p)
  p=skia.Paint(Color=0x60ffffff,Style=skia.Paint.kStroke_Style,StrokeWidth=.65);c.drawRoundRect(skia.Rect.MakeXYWH(.4,.4,w-.8,h-.8),r,r,p)
  c.restore()
 glass(48,340,624,96,48,16,18,.72 if dark else .58)
 position=(math.sin(t*math.pi*4)+1)/2
 glass(58+position*466,351,138,74,37,8,10,.8 if dark else .72)
 x=78+position*564
 glass(x-26,260,52,32,16,10,12,.24)
 fg=skia.ColorWHITE if dark else skia.ColorBLACK
 c.drawRect(skia.Rect.MakeXYWH(0,0,W,80),skia.Paint(Color=bg))
 c.drawString('Production lens / moving source / Skia CPU',24,26,font,skia.Paint(Color=fg))
 c.drawString('NOT Android UI; blur/RenderNode/gestures need device validation',24,52,font,skia.Paint(Color=fg))
 rgba=target.makeImageSnapshot().toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)
 if frame in [20,80]:target.makeImageSnapshot().save(str(outdir/('skia-model-dark.png' if dark else 'skia-model-light.png')))
 encoder.stdin.write(rgba.tobytes())
encoder.stdin.close();assert encoder.wait()==0
print('Rendered 4-second production lens diagnostic; Skia CPU, not Android/ColorOS.')
