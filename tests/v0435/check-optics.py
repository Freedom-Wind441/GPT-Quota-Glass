"""Execute exact production geometry against V0.43.4 optics; parameter evidence, not GPU rendering."""
from pathlib import Path
import subprocess,tempfile,json,re,math
root=Path(__file__).resolve().parents[2];src=(root/'src/com/shwan/quotaglass/GlassMaterial.java').read_text(encoding="utf-8");roles=re.search(r'enum Role \{([^}]+)\}',src).group(1)
def extract(s):
 a=s.index('        float expansion =');return s[a:s.index('        BackdropContent src =',a)]
def run(code):
 java='''public class Optics{enum Role{ROLES}static float density;static float dp(float n){return n*density;}static class Box{float w,h;Box(float W,float H){w=W;h=H;}void inset(float x,float y){w-=2*x;h-=2*y;}float width(){return w;}float height(){return h;}}
 static void emit(Role role,int mode,float press,float W,float H,float radius){Box shape=new Box(W,H);boolean liquid=mode==0&&role!=Role.DESTRUCTIVE;CODE
 System.out.println(role+","+mode+","+press+","+density+","+w+","+h+","+r+","+rim+","+amount+","+blur+","+pad);}
 public static void main(String[]args){float[][] sizes={{328,68,34},{280,48,24},{52,32,16},{32,24,12},{180,260,22}};for(float d:new float[]{1,1.5f,2.625f,4}){density=d;for(float[]s:sizes)for(Role r:Role.values())for(int m=0;m<3;m++)for(float p:new float[]{0,.5f,1})emit(r,m,p,s[0]*d,s[1]*d,s[2]*d);}}}'''.replace('ROLES',roles).replace('CODE',code)
 with tempfile.TemporaryDirectory() as t:
  p=Path(t);(p/'Optics.java').write_text(java, encoding="utf-8");subprocess.run(['java','com.sun.tools.javac.Main','--release','8','-d',t,str(p/'Optics.java')],check=True);out=subprocess.check_output(['java','-cp',t,'Optics'],text=True)
 return [line.split(',') for line in out.splitlines()]
old=run((root/'tests/v0435/baseline-optics.txt').read_text(encoding="utf-8"));new=run(extract(src));checks=0;ratios=[]
assert len(old)==len(new)==1260
for a,b in zip(old,new):
 assert a[:4]==b[:4];role,mode,press,density=b[:4];w,h,r,rim,amount,blur,pad=map(float,b[4:]);checks+=1
 assert all(math.isfinite(n) for n in [w,h,r,rim,amount,blur,pad]) and 0<rim<=r and amount<=min(w,h)*.4141
 assert pad>=amount+float(density)*3-.51
 if mode!='0' or role=='DESTRUCTIVE':assert a==b,'other materials and destructive control must retain optics'
 else:
  prior=float(a[8]);assert amount>prior,'liquid refraction must displace the source more than V0.43.4';ratios.append(amount/prior)
  assert a[4:8]==b[4:8] and a[9]==b[9],'shape, edge width and blur must stay unchanged'
# Hand-checked rest-state displacement for an uncapped Dock at density 1.
nav=next(b for b in new if b[:4]==['NAVIGATION','0','0.0','1.0'] and b[4:6]==['328.0','68.0']);assert abs(float(nav[8])-21.6)<.0001
summary={'parameter_cases':checks,'liquid_cases':len(ratios),'displacement_ratio_min':min(ratios),'displacement_ratio_max':max(ratios),'note':'exact production geometry in Java; no AGSL execution or GPU/visual/performance acceptance'}
(root/'docs/v0435/optics-results.json').write_text(json.dumps(summary,indent=2), encoding="utf-8");print('PASS optics '+json.dumps(summary))
