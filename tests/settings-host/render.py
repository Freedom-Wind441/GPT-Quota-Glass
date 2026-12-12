"""Comparison from captured production builder/row bounds; framework text metrics are substituted."""
from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
import json
root=Path(__file__).resolve().parents[2]
data=json.loads((root/'docs/v0403/settings-host-layout.json').read_text(encoding="utf-8"))
data['before']=json.loads((root/'docs/v0401/settings-host-layout.json').read_text(encoding="utf-8"))['after']
S=3
def font(size,bold=False):return ImageFont.truetype(str(root/'res/font'/('interface_semibold.ttf' if bold else 'interface_regular.ttf')),round(size*S))
def rgb(c):return tuple((c>>n)&255 for n in (16,8,0))
def draw_tree(draw,node,offset):
    x=node['x']+offset[0];y=node['y']+offset[1]
    if 'text' in node:
        if node.get('button'):draw.rounded_rectangle((x*S,y*S,(x+node['w'])*S,(y+node['h'])*S),radius=24*S,fill='#f2f6fc')
        x+=node.get('pl',0);y+=node.get('pt',0)
        for i,line in enumerate(node['lines']):
            anchor='rt' if node['gravity']&4 else 'mt' if node['gravity']==1 else 'lt'
            tx=x+node['w'] if anchor=='rt' else x+node['w']/2 if anchor=='mt' else x
            draw.text((tx*S,(y+i*node['size']*1.2)*S),line,font=font(node['size'],node.get('bold',False)),fill=rgb(node['color']),anchor=anchor)
    elif 'children' not in node and node['h']<=1:
        draw.line(((x*S,y*S),((x+node['w'])*S,y*S)),fill='#e9e9ed',width=S)
    for child in node.get('children',[]):draw_tree(draw,child,offset)

H=max(v['h'] for v in data.values())+174
panels=[]
for name in ['before','after']:
    im=Image.new('RGB',(352*S,H*S),'white');d=ImageDraw.Draw(im)
    d.text((24*S,18*S),'V0.40.1 · 修改前' if name=='before' else 'V0.40.2 · 修改后',font=font(12),fill='#595959')
    d.text((24*S,45*S),'设置',font=font(32,True),fill='#191919')
    draw_tree(d,data[name],(24,98))
    y=H-54
    d.text((24*S,y*S),'主机布局对比 · 非真机截图',font=font(11),fill='#595959')
    d.text((24*S,(y+20)*S),'字体与玻璃实际表现待真机验收',font=font(10),fill='#595959')
    path=root/'docs/v0403'/('settings-'+name+'.png');im.save(path);panels.append(im)
combined=Image.new('RGB',(720*S,H*S),'#eef1f6');combined.paste(panels[0],(0,0));combined.paste(panels[1],(368*S,0))
target=root/'docs/v0403/settings-comparison.png';combined.save(target);print(target)
