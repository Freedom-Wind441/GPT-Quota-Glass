"""Execute production foreground ramp and AGSL against transparent glyph diagnostics.
Skia CPU + extracted Java function; no Android RenderEffect/blur/UI execution."""
from pathlib import Path
import re,json,subprocess
import skia,numpy as np
root=Path(__file__).resolve().parents[1];out=root/'docs/dock-v03818'
text=(root/'src/com/shwan/quotaglass/GlassMaterial.java').read_text(encoding="utf-8")
ramp=re.search(r'static float tabRefraction\(float progress\)\{[^}]+\}',text).group(0)
code='public class TabRamp {'+ramp+'''public static void main(String[] args){
 for(float p:new float[]{-1,0,.01f,.05f,.1f,.25f,.5f,.75f,1,2})System.out.println(p+","+tabRefraction(p));
}}'''
work=root/'build/tab-ramp';work.mkdir(parents=True,exist_ok=True);(work/'TabRamp.java').write_text(code, encoding="utf-8")
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(work),str(work/'TabRamp.java')],check=True,capture_output=True)
levels=[list(map(float,l.split(','))) for l in subprocess.check_output(['java','-cp',str(work),'TabRamp'],text=True).splitlines()]
assert levels[0][1]==levels[1][1]==0 and levels[-1][1]==levels[-2][1]==1
assert levels==sorted(levels) and all(0<=s<=1 for _,s in levels)
fragment=text.split('static final String LENS =',1)[1].split('private final View owner',1)[0]
shader=''.join(json.loads(x) for x in re.findall(r'"(?:[^"\\]|\\.)*"',fragment))
effect=skia.RuntimeEffect.MakeForShader(shader)
count=0;witnesses=0;examples=[]
for d in [1,1.5,2,2.625,3,4]:
 for w,h in [(74.5,50),(46,50),(74.5,62),(104,70)]:
  w,h=w*d,h*d;pad=int(30*d);W,H=round(w)+2*pad,round(h)+2*pad
  s=skia.Surface(W,H);c=s.getCanvas();c.clear(0)
  # Black/color edges over transparency, with strokes crossing the old rim.
  for y in range(pad+2,round(pad+h-1),max(1,int(7*d))):
   c.drawRect(skia.Rect.MakeXYWH(pad+4*d,y,w-8*d,2*d),skia.Paint(Color=0xff191919))
  c.drawCircle(pad+w/2,pad+10*d,7*d,skia.Paint(Color=0xff2164af,Style=skia.Paint.kStroke_Style,StrokeWidth=2*d))
  im=s.makeImageSnapshot();original=im.toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)
  def render(amount,pressure):
   b=skia.RuntimeShaderBuilder(effect)
   for k,v in {'size':[w,h],'margin':float(pad),'radius':h/2,'width':min(h*.34,(9+3*pressure)*d),'amount':amount,'depth':.12,'dispersion':.06+.06*pressure}.items():b.setUniform(k,[float(x) for x in v] if isinstance(v,list) else float(v))
   b.setChild('content',im.makeShader(skia.TileMode.kClamp,skia.TileMode.kClamp))
   target=skia.Surface(W,H);target.getCanvas().drawPaint(skia.Paint(Shader=b.makeShader()))
   return target.makeImageSnapshot().toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)
  old=render(min(h*.3,10*d),0);assert np.any(old!=original);witnesses+=1
  for pressure,strength in levels:
   if pressure<0 or pressure>1:continue
   amount=min(h*.3,(10+4*pressure)*d)*(1+.15*pressure)*strength
   actual=render(amount,pressure)
   if pressure==0:assert np.array_equal(actual,original),'rest must be clear on every pixel'
   if pressure==1:assert np.any(actual!=original),'direct press retains foreground refraction'
   # Central safe band remains unchanged even in the strongest state.
   yy,xx=np.indices((H,W));q=np.stack([xx+.5-pad-w/2,yy+.5-pad-h/2],axis=-1)
   corner=np.abs(q)-(np.array([w/2,h/2])-h/2)
   sdf=np.linalg.norm(np.maximum(corner,0),axis=-1)+np.minimum(np.maximum(corner[:,:,0],corner[:,:,1]),0)-h/2
   interior=sdf<=-min(h*.34,(9+3*pressure)*d)
   assert np.array_equal(actual[interior],original[interior])
   if d==1 and w==74.5 and h==50 and pressure in [0,1]:examples.append(actual)
   count+=1
# Static production wiring: clear foreground is never mixed into backdrop sample,
# rest has no foreground blur/lens, and both display lists are released.
assert 'if(overlay!=null&&!layeredTabs)' in text
assert 'tabs.translate(pad-shape.left,pad-shape.top);overlay.draw(tabs)' in text
assert 'RenderEffect tabsEffect=null;' in text and 'if(tabsStrength>0&&tabsLens!=null)' in text
assert 'tabsSample.setRenderEffect(tabsEffect)' in text
assert 'canvas.drawRenderNode(sample);if(layeredTabs)canvas.drawRenderNode(tabsSample)' in text
assert 'if(tabsSample!=null)tabsSample.discardDisplayList()' in text
from PIL import Image,ImageDraw
pics=[Image.fromarray(x) for x in [old]+examples] # final old size can differ; show new rest/press only
pics=[Image.fromarray(x) for x in examples]
sheet=Image.new('RGBA',(pics[0].width*2,pics[0].height+24),'white')
for i,im in enumerate(pics):
 sheet.alpha_composite(im,(i*im.width,24))
ImageDraw.Draw(sheet).text((3,3),'clear rest | direct press (diagnostic)',fill='black')
sheet.convert('RGB').save(out/'foreground-diagnostic.png')
record={'production_java_ramp_cases':len(levels),'actual_agsl_transparent_foreground_cases':count,'v17_rest_distortion_witnesses':witnesses,'rest_all_pixels_unchanged':True,'direct_press_edge_refraction':True,'central_band_unchanged':True,'production_wiring_checked':True,'note':'CPU shader diagnostic, no Android blur/RenderNode/OEM visual proof.'}
(out/'foreground-results.json').write_text(json.dumps(record,indent=2)+'\n', encoding="utf-8")
print('PASS',json.dumps(record))

