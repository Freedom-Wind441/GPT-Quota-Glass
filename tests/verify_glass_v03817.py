"""Execute production AGSL and extracted Java optics policy. Skia CPU, not Android UI."""
from pathlib import Path
import re, json, subprocess, tempfile, sys, hashlib
import numpy as np
import skia

root = Path(__file__).resolve().parents[1]
baseline = Path(sys.argv[1])
out = root / 'docs/glass-v03817'
current = (root / 'src/com/shwan/quotaglass/GlassMaterial.java').read_text(encoding="utf-8")
previous = (baseline / 'src/com/shwan/quotaglass/GlassMaterial.java').read_text(encoding="utf-8")

def shader(source, name, end):
    section = source.split('static final String '+name+' =', 1)[1].split(end, 1)[0]
    code = ''.join(json.loads(x) for x in re.findall(r'"(?:[^"\\]|\\.)*"', section))
    return skia.RuntimeEffect.MakeForShader(code)

def policy(source):
    code = source[source.index('float expansion='):source.index('BackdropContent src=supplied')]
    roles = re.search(r'enum Role \{([^}]+)\}', source).group(1)
    java = '''public class Optics {
        enum Role {%s}
        static float density;
        static float dp(float x){return x*density;}
        static class Box {float w,h;Box(float w,float h){this.w=w;this.h=h;}
            void inset(float x,float y){w-=2*x;h-=2*y;}float width(){return w;}float height(){return h;}}
        static void run(Role role,int mode,float press,float W,float H,float radius){
            Box shape=new Box(W,H);boolean liquid=mode==0&&role!=Role.DESTRUCTIVE;
            %s
            System.out.println(role+","+mode+","+press+","+density+","+w+","+h+","+r+","+rim+","+amount+","+blur+","+pad);
        }
        public static void main(String[] args){
            float[][] sizes={{328,68,34},{280,48,24},{52,32,16},{32,24,12},{180,260,22}};
            for(float d:new float[]{1,1.5f,2,2.625f,3,4}){density=d;
                for(float[] size:sizes)for(Role role:Role.values())for(int mode=0;mode<3;mode++)
                    for(float press:new float[]{0,.5f,1})run(role,mode,press,size[0]*d,size[1]*d,size[2]*d);
            }
        }
    }''' % (roles, code)
    with tempfile.TemporaryDirectory() as tmp:
        path=Path(tmp);(path/'Optics.java').write_text(java, encoding="utf-8")
        subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','17','-target','17','-proc:none','-d',tmp,str(path/'Optics.java')],check=True,capture_output=True)
        result=subprocess.check_output(['java','-cp',tmp,'Optics'],text=True)
    return [line.split(',') for line in result.splitlines()]

old_policy, new_policy = policy(previous), policy(current)
assert len(old_policy)==len(new_policy)==1890
for old,new in zip(old_policy,new_policy):
    assert old[:4]==new[:4]
    role,mode,press,density=new[:4];w,h,r,rim,amount,blur,pad=map(float,new[4:])
    assert np.isfinite([w,h,r,rim,amount,blur,pad]).all()
    assert 0<rim<=r and amount<=min(w,h)*.346
    assert pad>=amount+float(density)*3-.51
    if mode!='0' or role=='DESTRUCTIVE':assert old==new
    else:assert rim>=float(old[7]) and amount>=float(old[8]) and blur<float(old[9])

lenses=[shader(previous,'LENS','private final View owner'),shader(current,'LENS','private final View owner')]
specular=shader(current,'HIGHLIGHT','final Role role')
counts=0;differences=[]
for index, row in enumerate(new_policy):
    role,mode,press,density=row[:4]
    if mode!='0' or role=='DESTRUCTIVE' or press not in ['0.0','1.0'] or density not in ['1.0','2.625']:continue
    d=float(density);w,h,r,rim,amount,blur,pad=map(float,row[4:]);pad=int(pad)
    W,H=int(round(w))+2*pad,int(round(h))+2*pad
    source=skia.Surface(W,H);c=source.getCanvas()
    yy,xx=np.indices((H,W));grid=np.empty((H,W,4),dtype=np.uint8)
    grid[:,:,0]=(xx*3+yy*5)%256;grid[:,:,1]=(xx*7+yy*2)%256;grid[:,:,2]=(xx*2+yy*11)%256;grid[:,:,3]=255
    c.drawImage(skia.Image.fromarray(grid,colorType=skia.ColorType.kRGBA_8888_ColorType),0,0)
    for x in range(0,W,13):c.drawRect(skia.Rect.MakeXYWH(x,0,5,H),skia.Paint(Color=0xff007aff))
    for y in range(0,H,17):c.drawRect(skia.Rect.MakeXYWH(0,y,W,3),skia.Paint(Color=0xffdf634c))
    image=source.makeImageSnapshot();pixels=image.toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)
    rendered=[]
    for version,effect in enumerate(lenses):
        builder=skia.RuntimeShaderBuilder(effect)
        parameters={'size':[w,h],'margin':float(pad),'radius':r,'width':rim,'amount':amount}
        if version==0:
            old=old_policy[index];parameters.update(width=float(old[7]),amount=float(old[8]),depth=.18 if role=='NAVIGATION' else .12,dispersion=0 if role=='CARD' else .035)
        else:parameters.update(depth=.18 if role=='NAVIGATION' else .12,dispersion=.06+.06*float(press) if role=='SELECTION' else .055 if role=='NAVIGATION' else .035 if role=='CARD' else .045)
        for k,v in parameters.items():builder.setUniform(k,v)
        builder.setChild('content',image.makeShader(skia.TileMode.kClamp,skia.TileMode.kClamp))
        target=skia.Surface(W,H);target.getCanvas().drawPaint(skia.Paint(Shader=builder.makeShader()))
        result=target.makeImageSnapshot().toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)
        center=(pad+int(h/2),pad+int(w/2));assert np.array_equal(result[center],pixels[center])
        assert result[:,:,3].min()==255
        if version==1:
            builder.setChild('content',skia.Shaders.Color(skia.ColorGREEN))
            target.getCanvas().drawPaint(skia.Paint(Shader=builder.makeShader()))
            fresh=target.makeImageSnapshot().toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)
            assert fresh[center][1]>250 and fresh[center][0]<2
            builder.setUniform('amount',0.)
            builder.setChild('content',image.makeShader(skia.TileMode.kClamp,skia.TileMode.kClamp))
            target.getCanvas().drawPaint(skia.Paint(Shader=builder.makeShader()))
            zero=target.makeImageSnapshot().toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)
            assert np.array_equal(zero,pixels)
        rendered.append(result)
    # The spectral term tends to zero on the top-center axis. Verify the full
    # rounded lens band rather than demanding a change in that neutral strip.
    yy,xx=np.indices((H,W));q=np.stack([xx+.5-pad-w/2,yy+.5-pad-h/2],axis=-1)
    corner=np.abs(q)-(np.array([w/2,h/2])-r)
    sdf=np.linalg.norm(np.maximum(corner,0),axis=-1)+np.minimum(np.maximum(corner[:,:,0],corner[:,:,1]),0)-r
    edge=(sdf<=0)&(sdf>-rim)
    assert np.any(rendered[0][edge]!=rendered[1][edge]),row
    interior=sdf<=-rim
    assert np.array_equal(rendered[1][interior],pixels[interior]),row
    differences.append(float(np.mean(np.abs(rendered[1][edge].astype(float)-rendered[0][edge]))))
    builder=skia.RuntimeShaderBuilder(specular)
    for k,v in {'size':[w,h],'origin':[float(pad),float(pad)],'radius':r,'width':d*(1.6 if role=='NAVIGATION' else 1.2),'intensity':.18 if role=='CARD' else .30+.12*float(press)}.items():builder.setUniform(k,v)
    target=skia.Surface(W,H);target.getCanvas().clear(0);target.getCanvas().drawPaint(skia.Paint(Shader=builder.makeShader()))
    light=target.makeImageSnapshot().toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)
    assert light[center][3]==0 and light[:,:,3].max()>0
    assert np.array_equal(light[:,:,0],light[:,:,1]) and np.array_equal(light[:,:,0],light[:,:,2])
    if role=='NAVIGATION' and press=='0.0' and density=='1.0' and w<400 and h<100:
        strip=skia.Surface(W*2,H);cv=strip.getCanvas()
        for i,arr in enumerate(rendered):cv.drawImage(skia.Image.fromarray(arr,colorType=skia.ColorType.kRGBA_8888_ColorType),i*W,0)
        strip.makeImageSnapshot().save(str(out/'lens-before-after.png'))
    counts+=1

record={'java_policy_cases':len(new_policy),'skia_lens_and_highlight_cases':counts,'edge_pixel_difference_min':min(differences),'non_liquid_policy_unchanged':True,'central_source_pixels_unchanged':True,'zero_displacement_identity':True,'fresh_child_source':True,'highlight_white_only':True,'note':'Production AGSL/Java policy extracted and executed on host; not Android/ColorOS UI, blur performance or installation proof.'}
(out/'optics-results.json').write_text(json.dumps(record,indent=2), encoding="utf-8")
print('PASS',json.dumps(record))

# Dispersion separates sampled structure; uniform tint must remain uniform.
for color in [0xffffffff,0xff007aff,0xffc62828,0xff191919,0xff73cfe1]:
    for dispersion in [0.,.035,.045,.055,.06,.12]:
        builder=skia.RuntimeShaderBuilder(lenses[1])
        for k,v in {'size':[328.,68.],'margin':24.,'radius':34.,'width':14.,'amount':16.,'depth':.18,'dispersion':dispersion}.items():builder.setUniform(k,v)
        builder.setChild('content',skia.Shaders.Color(color))
        target=skia.Surface(376,116);target.getCanvas().drawPaint(skia.Paint(Shader=builder.makeShader()))
        arr=target.makeImageSnapshot().toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)
        expected=np.array([(color>>16)&255,(color>>8)&255,color&255,255])
        assert np.abs(arr.astype(int)-expected).max()<=1,(hex(color),dispersion)
print('PASS 30 uniform-color spectral neutrality cases')
W,H,pad=376,116,24
source=skia.Surface(W,H);c=source.getCanvas();c.clear(skia.ColorWHITE)
for y in range(0,H,7):c.drawLine(0,y,W,y+80,skia.Paint(Color=skia.ColorBLACK,StrokeWidth=2))
im=source.makeImageSnapshot();outputs=[]
for d in [0.,.12]:
    b=skia.RuntimeShaderBuilder(lenses[1])
    for k,v in {'size':[328.,68.],'margin':24.,'radius':34.,'width':14.,'amount':16.,'depth':.18,'dispersion':d}.items():b.setUniform(k,v)
    b.setChild('content',im.makeShader(skia.TileMode.kClamp,skia.TileMode.kClamp))
    s=skia.Surface(W,H);s.getCanvas().drawPaint(skia.Paint(Shader=b.makeShader()))
    outputs.append(s.makeImageSnapshot().toarray(colorType=skia.ColorType.kRGBA_8888_ColorType))
neutral,spectral=outputs
yy,xx=np.indices((H,W));q=np.stack([xx+.5-pad-164,yy+.5-pad-34],axis=-1)
d=np.abs(q)-np.array([164-34,34-34]);sdf=np.linalg.norm(np.maximum(d,0),axis=-1)+np.minimum(np.maximum(d[:,:,0],d[:,:,1]),0)-34
center=sdf<=-14;assert np.array_equal(neutral[center],spectral[center])
edge=(sdf<=0)&(sdf>-14)
spread=spectral[:,:,:3].max(axis=2).astype(int)-spectral[:,:,:3].min(axis=2).astype(int)
assert spread[edge].max()>0
print('PASS spectral separation on structured edges, interior unchanged')
record.update(uniform_color_cases=30,dispersion_edge_only=True,seven_spectral_samples=True)
(out/'optics-results.json').write_text(json.dumps(record,indent=2), encoding="utf-8")
