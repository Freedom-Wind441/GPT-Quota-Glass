"""Independent XML weight-space/font model. Does not execute Android or ColorOS."""
from pathlib import Path
import xml.etree.ElementTree as E
from PIL import ImageFont
from fontTools.ttLib import TTFont
r=Path(__file__).resolve().parents[1];a='{http://schemas.android.com/apk/res/android}'

def unit(s,scale=1):return float(s[:-2])*(scale if s.endswith('sp') else 1)
def measure(x,w,h,out,single=False,details=True):
 if single and x.get(a+'id','')=='@+id/widget_cell_1' or not details and x.get(a+'id','').startswith('@+id/dual_detail_'):return
 pad=unit(x.get(a+'padding','0dp'));w-=2*pad;h-=2*pad
 out[x.get(a+'id','')]=(max(0,w),max(0,h),x)
 kids=[k for k in x if not(single and k.get(a+'id','')=='@+id/widget_cell_1') and not(not details and k.get(a+'id','').startswith('@+id/dual_detail_'))]
 if not kids:return
 if x.tag=='LinearLayout':
  vertical=x.get(a+'orientation','horizontal')=='vertical';axis='layout_height' if vertical else 'layout_width';total=h if vertical else w
  fixed=sum(unit(k.get(a+axis,'0dp')) if k.get(a+axis,'').endswith('dp') else 0 for k in kids)
  margins=sum(unit(k.get(a+('layout_marginTop' if vertical else 'layout_marginStart'),'0dp')) for k in kids)
  weight=sum(float(k.get(a+'layout_weight','0')) for k in kids)
  for k in kids:
   s=k.get(a+axis);extent=(total-fixed-margins)*float(k.get(a+'layout_weight','0'))/weight if s=='0dp' and weight else total if s=='match_parent' else unit(s)
   cross=(w if vertical else h)-unit(k.get(a+('layout_marginStart' if vertical else 'layout_marginTop'),'0dp'))
   measure(k,cross if vertical else extent,extent if vertical else cross,out,single,details)
 else:
  for k in kids:measure(k,w,h,out,single,details)
fonts={}
def metrics(family,text,size,bold=False):
 name=(family.split('/')[-1].replace('_sans','')+('_semibold' if bold else '_regular')+'.ttf') if family.startswith('@font') else None
 fontpath=r/'res/font'/name if name else Path('/usr/share/fonts/truetype/dejavu/DejaVuSans'+('-Bold' if bold else '')+'.ttf')
 key=(str(fontpath),size)
 if key not in fonts:fonts[key]=ImageFont.truetype(str(fontpath),size)
 f=fonts[key];fkey=('fallback',size)
 if fkey not in fonts:fonts[fkey]=ImageFont.truetype(str(r/'res/font/interface_regular.ttf'),size)
 fallback=fonts[fkey]
 # Bundled Roboto/Inter and host DejaVu lack CJK: model a supplied CJK fallback explicitly.
 width=sum(fallback.getlength(c) if ord(c)>0x2e80 else f.getlength(c) for c in text)
 asc,desc=f.getmetrics();fa,fd=fallback.getmetrics()
 return width,max(asc+desc,fa+fd) if any(ord(c)>0x2e80 for c in text) else asc+desc

def fit(x,w,h,text,scale=1):
 lo=int(unit(x.get(a+'autoSizeMinTextSize'),scale));hi=int(unit(x.get(a+'autoSizeMaxTextSize'),scale));family=x.get(a+'fontFamily');bold=x.get(a+'textStyle')=='bold'
 good=[s for s in range(lo,hi+1) if metrics(family,text,s,bold)[0]<=w+.01 and metrics(family,text,s,bold)[1]<=h+.01]
 assert good,('no readable size',x.get(a+'id'),family,text,round(w,2),round(h,2),lo,metrics(family,text,lo,bold))
 return max(good)

def policy(w,h,scale,dual):
 import csv
 if not hasattr(policy,'rows'):
  with (r/'build/widget-policy.csv').open(encoding="utf-8") as f:
   policy.rows={(int(x['w']),int(x['h']),float(x['scale']),x['dual']=='true'):(x['family'],x['details']=='true') for x in csv.DictReader(f)}
 return policy.rows[w,h,scale,dual]

def main():
 cases=0
 for w,h in [(120,80),(220,80),(300,80),(120,130),(300,130),(120,253),(120,254),(120,255),(120,320),(220,320),(220,560),(279,180),(280,180),(300,180),(480,320),(480,560)]:
  for scale in [1,1.3,1.5,2]:
   for dual in [False,True]:
    family,details=policy(w,h,scale,dual)
    for suffix in ['', '_system','_roboto','_serif','_inter']:
     root=E.parse(r/f'res/layout/widget_{family}{suffix}.xml').getroot();root.set(a+'padding',str(max(8,min(20,int(min(w,h)*.05+.5))))+'dp');out={};measure(root,w,h,out,not dual,details)
     for n in range(2 if dual else 1):
      for label in ['5H剩余','本周剩余','本周剩余·旧','Wk left','Wk left·old','5H left·old','Chat left·old','Mo left·old']:
       x,y,t=out[f'@+id/dual_title_{n}'];fit(t,x,y,label,scale);cases+=1
      for value in ['0%','9%','65%','100%','—']:
       key='widget_ring_value' if family in ['columns','stack'] else 'dual_value';x,y,t=out[f'@+id/{key}_{n}'];fit(t,x,y,value,scale);cases+=1
      if details:
       x,y,t=out[f'@+id/dual_detail_{n}'];fit(t,x,y,'999天23小时后重置',scale);cases+=1
 # Frozen same XML growth and shrink, saturating at each requested cap.
 for family,base in [('columns',(300,180)),('stack',(220,560)),('vertical',(120,320)),('rows',(220,80))]:
  root=E.parse(r/f'res/layout/widget_{family}.xml').getroot();small={};large={};measure(root,*base,small);measure(root,base[0]*2,base[1]*2,large)
  for id,label in [('dual_title_0','5H剩余'),('widget_ring_value_0' if family in ['columns','stack'] else 'dual_value_0','65%')]:
   w,h,x=small['@+id/'+id];W,H,_=large['@+id/'+id];before=fit(x,w,h,label);after=fit(x,W,H,label)
   assert after>before or before>=unit(x.get(a+'autoSizeMaxTextSize'))-2,(family,id,before,after)
 print('PASS',cases,'XML/font-fit scenarios: four arrangements, single/dual, 0/9/65/100/unknown, long resets, five fonts and scale 1–2; frozen-view growth caps (HOST MODEL)')
if __name__=='__main__':main()
