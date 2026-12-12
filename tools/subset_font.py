"""Usage: python3 tools/subset_font.py /path/to/font.ttf [interface|serif]
Source: google/fonts ofl/notosanssc or ofl/notoserifsc (OFL; license in assets).
Include shipped source, resources and translations + ASCII. Dynamic text uses fallback.
Requires fonttools, brotli; font is source input, not downloaded by this script.
"""
from pathlib import Path
import sys
from fontTools.ttLib import TTFont
from fontTools import subset
from fontTools.varLib.instancer import instantiateVariableFont
root = Path(__file__).resolve().parents[1]
family = sys.argv[2] if len(sys.argv)>2 else 'interface'
if family not in ('interface', 'serif'): raise ValueError('Unknown font family')
text = ''.join(p.read_text(encoding="utf-8") for folder in ('src', 'res', 'assets') for p in (root / folder).rglob('*') if p.suffix in ('.java', '.xml', '.json'))
text += ''.join(chr(n) for n in range(32, 127)) + '‹›−—…％分钟小时天未知剩余重置'
for weight, name in ((400, 'regular'), (600, 'semibold')):
    font = TTFont(sys.argv[1])
    options = subset.Options()
    options.layout_features = ['*']
    worker = subset.Subsetter(options=options)
    previous = TTFont(root / 'res' / 'font' / (family + '_' + name + '.ttf'))
    worker.populate(unicodes={ord(c) for c in text} | set(previous.getBestCmap()))
    worker.subset(font)
    font = instantiateVariableFont(font, {'wght': weight}, inplace=True, updateFontNames=True)
    font.save(root / 'res' / 'font' / (family + '_' + name + '.ttf'))
print('Generated ' + family + ' from shipped text; check coverage before delivery')
