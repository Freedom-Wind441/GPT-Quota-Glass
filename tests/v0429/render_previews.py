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
  if 'text' in n:
   f=fonts(n['size'],n.get('bold',False));color=rgba(n['color'])
   if tag=='theme:primary':color=(255,255,255)
   lineheight=n['size']*1.4*scale;lines=wrapped(n['text'],f,(w-pl-pr)*scale)
   yy=(y+pt)*scale
   for line in lines:
    tw=f.getlength(line);xx=(x+pl)*scale
    if n.get('gravity',0)&8:xx=(x+w-pr)*scale-tw
    elif n.get('gravity',0)==1:xx=(x+w/2)*scale-tw/2
    d.text((xx,yy),line,font=f,fill=color);yy+=lineheight
  children=n.get('children',[]);xx=x+pl;yy=y+pt
  for c in children:
   if not c['visible']:continue
   top=c.get('top',0);bottom=c.get('bottom',0)
   draw(c,xx,yy+top)
   if n.get('orientation',1)==0:xx+=c['width']
   else:yy+=top+c['height']+bottom
 draw(tree,24,36)
 return im
names=['daily-0-1-0-1.0','daily-1-2-0-1.0','daily-1-1-1-2.0','unread','empty','plan']
images=[render(root/'docs/v0429/view-trees'/f'{name}.json') for name in names]
for im,name in zip(images,names):im.save(root/'docs/v0429'/f'preview-{name}.png')
w=720;h=1600;sheet=Image.new('RGB',(3*w,2*h),(232,232,237))
for i,im in enumerate(images):
 # Crop to the first 800 dp only, preserving the original scale and labeling the model.
 sheet.paste(im.crop((0,0,w,min(h,im.height))),(i%3*w,i//3*h))
sheet.save(root/'docs/v0429/layout-contact-sheet.png')
print('Rendered six production-tree host previews; text metrics approximate, no real glass/GPU claim')
