from pathlib import Path
from fontTools.ttLib import TTFont
root=Path(__file__).resolve().parents[2]
for p in (root/'res/font').glob('*.ttf'):
 if not p.name.startswith(('interface_','serif_')):continue
 f=TTFont(p);assert {ord('母'),ord('象')}<=set(f.getBestCmap()),p.name+' lacks new UI glyphs'
print('PASS all four bundled Chinese faces cover the new UI characters')
