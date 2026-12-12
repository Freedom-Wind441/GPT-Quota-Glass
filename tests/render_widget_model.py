import sys
from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
import xml.etree.ElementTree as E
r=Path(__file__).resolve().parents[1];sys.path.insert(0,str(r/'tests'))
from verify_widget_resize import a,unit,fit,policy
wall=Image.open(r/'docs/verification-v0379/wallpaper-crop.png').convert('RGB')
font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',14)
canvas=Image.new('RGB',(1080,1390),'#e7e8eb');draw=ImageDraw.Draw(canvas)
draw.text((20,12),'XML / font geometry model - NOT Android / ColorOS screenshots',font=font,fill='#18202b')

def positions(x,rect,out,details):
 if not details and x.get(a+'id','').startswith('@+id/dual_detail_'):return
 X,Y,w,h=rect;pad=unit(x.get(a+'padding','0dp'));X+=pad;Y+=pad;w-=pad*2;h-=pad*2
 out[x.get(a+'id','')]=(X,Y,w,h,x)
 kids=[k for k in x if details or not k.get(a+'id','').startswith('@+id/dual_detail_')]
 if x.tag=='LinearLayout':
  vertical=x.get(a+'orientation','horizontal')=='vertical';axis='layout_height' if vertical else 'layout_width';total=h if vertical else w
  fixed=sum(unit(k.get(a+axis,'0dp')) if k.get(a+axis,'').endswith('dp') else 0 for k in kids)
  margins=sum(unit(k.get(a+('layout_marginTop' if vertical else 'layout_marginStart'),'0dp')) for k in kids);weight=sum(float(k.get(a+'layout_weight','0')) for k in kids);pos=0
  for k in kids:
   s=k.get(a+axis);ex=(total-fixed-margins)*float(k.get(a+'layout_weight','0'))/weight if s=='0dp' and weight else total if s=='match_parent' else unit(s)
   pos+=unit(k.get(a+('layout_marginTop' if vertical else 'layout_marginStart'),'0dp'));cross=unit(k.get(a+('layout_marginStart' if vertical else 'layout_marginTop'),'0dp'))
   positions(k,(X+cross if vertical else X+pos,Y+pos if vertical else Y+cross,w-cross if vertical else ex,ex if vertical else h-cross),out,details);pos+=ex
 else:
  for k in kids:positions(k,(X,Y,w,h),out,details)

for row,(w,h) in enumerate([(300,80),(300,180),(120,320),(220,560)]):
 family,details=policy(w,h,1,True)
 for col,bg in enumerate(['black','white','wallpaper']):
  base=wall.resize((w,h)) if col==2 else Image.new('RGB',(w,h),bg)
  layer=Image.new('RGBA',(w,h));ld=ImageDraw.Draw(layer);ld.rounded_rectangle((0,0,w-1,h-1),24,fill=(236,244,252,164),outline=(255,255,255,112),width=1)
  image=Image.alpha_composite(base.convert('RGBA'),layer);d=ImageDraw.Draw(image);out={};root=E.parse(r/f'res/layout/widget_{family}.xml').getroot();root.set(a+'padding',str(max(8,min(20,int(min(w,h)*.05+.5))))+'dp');positions(root,(0,0,w,h),out,details)
  for n in range(2):
   ratio=[.65,.87][n]
   rid=f'@+id/widget_ring_{n}'
   if rid in out:
    X,Y,W,H,x=out[rid];edge=min(W,H);bounds=(X+(W-edge)/2+edge*.045,Y+(H-edge)/2+edge*.045,X+(W+edge)/2-edge*.045,Y+(H+edge)/2-edge*.045)
    d.ellipse(bounds,outline=(74,84,99,96),width=max(2,round(edge*.055)));d.arc(bounds,-90,-90+ratio*360,fill='#00467f',width=max(2,round(edge*.055)))
   rid=f'@+id/dual_meter_{n}'
   if rid in out:
    X,Y,W,H,x=out[rid];d.rectangle((X,Y,X+W,Y+H),fill='#8594a7');d.rectangle((X,Y+H*(1-ratio) if family=='vertical' else Y,X+(W if family=='vertical' else W*ratio),Y+H),fill='#00467f')
   for key,text in [(f'dual_title_{n}',['5H剩余','本周剩余'][n]),(f'widget_ring_value_{n}' if family in ['columns','stack'] else f'dual_value_{n}',['65%','87%'][n]),(f'dual_detail_{n}',['1小时55分后重置','6天15小时后重置'][n])]:
    if '@+id/'+key not in out:continue
    X,Y,W,H,x=out['@+id/'+key];size=fit(x,W,H,text);bold=x.get(a+'textStyle')=='bold';f=ImageFont.truetype(str(r/'res/font'/('interface_semibold.ttf' if bold else 'interface_regular.ttf')),size)
    b=d.textbbox((0,0),text,font=f);tw=b[2]-b[0];th=b[3]-b[1];tx=X+(W-tw)/2
    if family=='rows':tx=X if 'title' in key else X+W-tw
    d.text((tx,Y+(H-th)/2-b[1]),text,font=f,fill='#101722')
  # Collage cells use original model pixels; no simulated blur.
  ox=col*350+25+(300-w)//2;oy=[50,180,410,770][row]
  canvas.paste(image.convert('RGB'),(ox,oy));draw.text((col*350+25,oy+h+8),f'{family} {w}x{h} / {bg}',font=font,fill='#18202b')
canvas.save(r/'docs/verification-v0379/host-model.png')
