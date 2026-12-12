"""Render production-tree HOST layout previews; no Android/GPU/material screenshot claim."""
from pathlib import Path
import json,math
from PIL import Image,ImageDraw,ImageFont
root=Path(__file__).resolve().parents[2]
fontroot=root/'res/font'
font=fontroot/'interface_regular.ttf';bold=fontroot/'interface_semibold.ttf'
scale=2

def rgba(n):return ((n>>16)&255,(n>>8)&255,n&255)
def fonts(size,heavy=False):return ImageFont.truetype(str(bold if heavy else font),max(1,round(size*scale)))
def wrapped(text,f,w):
 lines=[]
 for paragraph in text.split('\n'):
  line=''
  for char in paragraph:
   if line and f.getlength(line+char)>max(1,w):lines.append(line);line=char
   else:line+=char
  lines.append(line)
 return lines

def render(path):
 data=json.loads(path.read_text(encoding="utf-8"));tree=data['tree'];background=rgba(data['palette']['background']);card=rgba(data['palette']['card'])
 h=min(1250,tree['height']+54);im=Image.new('RGB',(360*scale,int(h*scale)),background);d=ImageDraw.Draw(im)
 d.text((12*scale,7*scale),'主机版式预览 · 合成数据 · 非 Android 截图',font=fonts(10),fill=(135,135,145))
 def draw(n,x,y):
  if not n['visible']:return
  w=n['width'];h=n['height'];pl,pt,pr,pb=n['pad'];kind=n['type'];tag=n.get('tag','')
  if kind=='GlassLayout':d.rounded_rectangle((x*scale,y*scale,(x+w)*scale,(y+h)*scale),radius=24*scale,fill=card)
  if tag=='theme:primary':d.rounded_rectangle((x*scale,y*scale,(x+w)*scale,(y+h)*scale),radius=24*scale,fill=(38,120,214))
  if kind=='GlassSegmentedControl':d.rounded_rectangle((x*scale,y*scale,(x+w)*scale,(y+h)*scale),radius=24*scale,fill=card)
  if 'plot' in n:
   for cmd in n['plot']:
    args=cmd['args'];color=rgba(cmd['color']);stroke=max(1,round(cmd['stroke']*scale));kind=cmd['kind'];style=cmd['style']
    if kind=='line':
     d.line(((x+args[0])*scale,(y+args[1])*scale,(x+args[2])*scale,(y+args[3])*scale),fill=color,width=stroke)
    elif kind=='selection':
     box=((x+args[0])*scale,(y+args[1])*scale,(x+args[2])*scale,(y+args[3])*scale)
     if style=='STROKE':d.rounded_rectangle(box,radius=args[4]*scale,outline=color,width=stroke)
     else:d.rounded_rectangle(box,radius=args[4]*scale,fill=color)
    elif kind=='circle':
     cx,cy,r=args;box=((x+cx-r)*scale,(y+cy-r)*scale,(x+cx+r)*scale,(y+cy+r)*scale)
     if style=='STROKE':d.ellipse(box,outline=color,width=stroke)
     else:d.ellipse(box,fill=color)
    elif kind=='text':
     text,tx,ty=args;f=fonts(cmd['size']);tw=f.getlength(text);align=cmd['align'];offset=tw if align=='RIGHT' else tw/2 if align=='CENTER' else 0
     d.text(((x+tx)*scale-offset,(y+ty)*scale),text,font=f,anchor='ls',fill=color)
  if 'text' in n:
   f=fonts(n['size'],n.get('bold',False));color=rgba(n['color'])
   if tag=='theme:primary':color=(255,255,255)
   lineheight=n['size']*1.4*scale;lines=wrapped(n['text'],f,(w-pl-pr)*scale)
   yy=(y+pt)*scale;offset=0
   for line in lines:
    tw=f.getlength(line);xx=(x+pl)*scale
    if n.get('gravity',0)&8:xx=(x+w-pr)*scale-tw
    elif n.get('gravity',0)==1:xx=(x+w/2)*scale-tw/2
    for j,ch in enumerate(line):
     tint=color
     for start,end,span_color in n.get('spans',[]):
      if start<=offset+j<end:tint=rgba(span_color)
     d.text((xx,yy),ch,font=f,fill=tint);xx+=f.getlength(ch)
    offset+=len(line)
    if n['text'][offset:offset+1]=='\n':offset+=1
    yy+=lineheight
  children=n.get('children',[]);xx=x+pl;yy=y+pt
  for c in children:
   if not c['visible']:continue
   top=c.get('top',0);bottom=c.get('bottom',0)
   draw(c,xx,yy+top)
   if n.get('orientation',1)==0:xx+=c['width']
   else:yy+=top+c['height']+bottom
 draw(tree,24,36)
 return im
names=['stack7','stack30','dark30','english30','large30','fallback30']
images=[render(root/'docs/v04212/trend-trees'/f'{name}.json') for name in names]
for im,name in zip(images,names):im.save(root/'docs/v04212'/f'preview-{name}.png')
w=720;h=1600;sheet=Image.new('RGB',(3*w,2*h),(232,232,237))
for i,im in enumerate(images):
 # Crop to the first 800 dp only, preserving the original scale and labeling the model.
 sheet.paste(im.crop((0,0,w,min(h,im.height))),(i%3*w,i//3*h))
sheet.save(root/'docs/v04212/trend-contact-sheet.png')
print('Rendered six production-tree host previews; text metrics approximate, no real glass/GPU claim')
