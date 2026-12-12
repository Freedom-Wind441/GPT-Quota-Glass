"""Render production Canvas commands with illustrative layout. Not an Android screenshot."""
from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
import json
root=Path(__file__).resolve().parents[2]
data=json.loads((root/'docs/v0400/chart-host-commands.json').read_text(encoding="utf-8"))
S=3
def color(value):
    return tuple((value>>n)&255 for n in (16,8,0))
def font(size,bold=False):
    return ImageFont.truetype(str(root/'res/font'/('interface_semibold.ttf' if bold else 'interface_regular.ttf')),round(size*S))
def text(draw,xy,value,size=13,fill='#595959',bold=False,align='LEFT',baseline=False):
    f=font(size,bold);x,y=[round(v*S) for v in xy]
    anchor=('l' if align=='LEFT' else 'm' if align=='CENTER' else 'r')+('s' if baseline else 't')
    draw.text((x,y),value,font=f,fill=fill,anchor=anchor)
def chart(draw,commands,offset):
    ox,oy=offset
    def point(x,y):return ((ox+x)*S,(oy+y)*S)
    for cmd in commands:
        kind=cmd['kind'];args=cmd['args'];ink=color(cmd['color']);stroke=max(1,round(cmd['stroke']*S))
        if kind=='line':draw.line([point(*args[:2]),point(*args[2:])],fill=ink,width=stroke)
        elif kind=='text':text(draw,(ox+args[1],oy+args[2]),args[0],cmd['size'],ink,align=cmd['align'],baseline=True)
        elif kind=='selection':draw.rounded_rectangle([point(*args[:2]),point(*args[2:4])],radius=args[4]*S,fill=ink)
        elif kind=='circle':
            x,y,r=args;draw.ellipse([point(x-r,y-r),point(x+r,y+r)],fill=ink)
        elif kind=='path':
            segment=[]
            for part in args[0]:
                if part[0]=='round':
                    _,l,t,r,b,radius=part
                    draw.rounded_rectangle([point(l,t),point(r,b)],radius=radius*S,fill=ink)
                    draw.rectangle([point(l,min(b,t+radius)),point(r,b)],fill=ink)
                elif part[0]=='move':
                    if len(segment)>1:draw.line(segment,fill=ink,width=stroke,joint='curve')
                    segment=[point(*part[1:])]
                elif part[0]=='line':segment.append(point(*part[1:]))
            if len(segment)>1:draw.line(segment,fill=ink,width=stroke,joint='curve')

for name in ['today','seven']:
    im=Image.new('RGB',(376*S,896*S),'white');d=ImageDraw.Draw(im)
    text(d,(24,22),'V0.40.0',12)
    text(d,(24,49),'记录',32,'#191919',True)
    for index,label in enumerate(['今天','近七天']):
        x=24+index*168;active=(name=='today')==(index==0)
        d.rounded_rectangle((x*S,99*S,(x+160)*S,147*S),radius=24*S,fill='#007aff' if active else '#f1f4f8')
        text(d,(x+80,112),label,16,'white' if active else '#0068d6',align='CENTER')
    text(d,(24,164),'记录仅保存在本机',13)
    for index,key in enumerate(['remaining','consumption']):
        card=data[name][key];y=192+index*304
        d.rounded_rectangle((24*S,y*S,352*S,(y+288)*S),radius=24*S,fill='#f7f8fa',outline='#edf0f5',width=S)
        text(d,(40,y+18),card['heading'],17,'#191919',True)
        text(d,(325,y+18),'ⓘ',17,align='CENTER')
        text(d,(40,y+46),card['when'],13)
        for slot,m in enumerate(card['metrics']):
            x=40+slot*148
            ink=color(m['color'])
            if name=='today' and key=='remaining' and slot==1:
                d.line(((x*S,(y+80)*S),((x+12)*S,(y+80)*S)),fill=ink,width=2*S)
            else:d.rounded_rectangle((x*S,(y+76)*S,(x+7)*S,(y+83)*S),radius=2*S,fill=ink)
            text(d,(x+18,y+74),m['name'],12)
            text(d,(x,y+96),m['value'],26,'#191919',True)
        chart(d,card['commands'],(40,y+116))
    text(d,(24,804),'点按或拖动时，两张图同步选择。',12)
    d.rounded_rectangle((24*S,832*S,352*S,878*S),radius=23*S,fill='#f3f5f9')
    text(d,(80,846),'额度',12,align='CENTER');text(d,(188,846),'记录',12,'#007aff',True,align='CENTER');text(d,(296,846),'设置',12,align='CENTER')
    text(d,(188,884),'主机渲染预览 · 示例数据 · 非真机截图',9,align='CENTER')
    target=root/'docs/v0400'/('records-'+name+'-preview.png');im.save(target)
    print(target)
