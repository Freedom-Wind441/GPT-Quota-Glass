"""Verify bundled Song regular/semibold cover current shipped UI text, not screenshots."""
from pathlib import Path
from fontTools.ttLib import TTFont
import sys,json
root=Path(sys.argv[1]) if len(sys.argv)>1 else Path(__file__).resolve().parents[1]
text=''.join(p.read_text(encoding="utf-8") for directory in ('src','res','assets')
             for p in (root/directory).rglob('*') if p.suffix in ('.java','.xml','.json'))
required={ord(c) for c in text if '\u4e00'<=c<='\u9fff'}|set(range(32,127))
required|={ord(c) for c in '‹›−—…％分钟小时天未知剩余重置'}
for family in ('serif','interface'):
 for suffix,weight in [('regular',400),('semibold',600)]:
    font=TTFont(root/'res/font'/(family+'_'+suffix+'.ttf'))
    missing=required-set(font.getBestCmap())
    assert not missing, 'Missing '+family+' glyphs: '+''.join(map(chr,sorted(missing)))
    assert font['OS/2'].usWeightClass==weight,'Incorrect font weight'
    assert not any(font.getBestCmap()[cp]=='.notdef' for cp in required),'Placeholder glyph in cmap'
    print('PASS '+family+' '+suffix+': '+str(len(required))+' shipped glyphs; weight '+str(weight))
