"""Render captured metric boxes; a full annotation font is supplied separately for prose."""
from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
import argparse,json
parser=argparse.ArgumentParser();parser.add_argument('--annotation-font',required=True);args=parser.parse_args()
r=Path(__file__).resolve().parents[2];data=json.loads((r/'docs/v0403/text-metrics-host.json').read_text(encoding="utf-8"));S=3;W=1120;H=880;im=Image.new('RGB',(W*S,H*S),'#fff');d=ImageDraw.Draw(im)
def font(n,b=False):
 f=ImageFont.truetype(args.annotation_font,n*S)
 try:f.set_variation_by_axes([600 if b else 400])
 except (OSError,ValueError):pass
 return f
d.text((28*S,18*S),'字体纵向节奏 · 主机度量对比',font=font(24,True),fill='#191919')
d.text((28*S,58*S),'非 Android 截图；系统字体使用参考替身，字形与胶囊材质需真机检查。',font=font(13),fill='#666')
for i,(name,ft) in enumerate(zip(['思源黑体','系统参考','Roboto','思源宋体','Inter'],['interface','roboto','roboto','serif','inter'])):
 x=28+i*215;d.text((x*S,108*S),name,font=font(17,True),fill='#191919');entry=data[str(i)]
 for phase,y in [('before',158),('after',490)]:
  d.text((x*S,y*S),'修改前' if phase=='before' else '修改后',font=font(12),fill='#666');title=entry['title'];row=entry['row'];top=title['beforeTop'] if phase=='before' else title['top'];bottom=title['beforeBottom'] if phase=='before' else title['bottom'];h=bottom-top
  d.rounded_rectangle((x*S,(y+28)*S,(x+198)*S,(y+28+h)*S),radius=5*S,fill='#eef3f8');baseline=y+28-top
  d.line((x*S,baseline*S,(x+198)*S,baseline*S),fill='#cad7e6',width=S)
  f=ImageFont.truetype(str(r/'res/font'/(ft+'_regular.ttf')),32*S);d.text((x*S,baseline*S),'Settings',font=f,fill='#191919',anchor='ls')
  rt=row['beforeTop'] if phase=='before' else row['top'];rb=row['beforeBottom'] if phase=='before' else row['bottom'];lineY=y+28+h+18
  for j in range(2):
   d.rounded_rectangle((x*S,(lineY+j*(rb-rt+12))*S,(x+198)*S,(lineY+j*(rb-rt+12)+rb-rt)*S),radius=4*S,fill='#f5f7fa');f=ImageFont.truetype(str(r/'res/font'/(ft+'_regular.ttf')),17*S);d.text((x*S,(lineY+j*(rb-rt+12)-rt)*S),'Theme and color' if j==0 else 'Notifications',font=f,fill='#191919',anchor='ls')
  d.text((x*S,(y+278)*S),f'标题 {h}px · 正文 {rb-rt}px',font=font(11),fill='#666')
d.text((28*S,838*S),'捆绑字体真实字形与生产度量输出；未模拟 OEM 字体、GPU 或原生触摸。',font=font(12),fill='#666')
im.save(r/'docs/v0403/font-rhythm-comparison.png')
