"""Append only missing CJK glyphs; preserve every existing glyph ID, outline and metric."""
from pathlib import Path
from copy import deepcopy
import hashlib, json, sys
from fontTools.ttLib import TTFont
from fontTools import subset
from fontTools.varLib.instancer import instantiateVariableFont

root = Path(__file__).resolve().parents[2]
text = ''.join(p.read_text(encoding='utf-8') for directory in ('src','res','assets')
              for p in (root/directory).rglob('*') if p.suffix in ('.java','.xml','.json'))
required = {ord(c) for c in text if '\u4e00' <= c <= '\u9fff'}
results = []
for family, source in [('interface','NotoSansSC.ttf'),('serif','NotoSerifSC.ttf')]:
    original = root/'build/tools'/source
    for weight, suffix in [(400,'regular'),(600,'semibold')]:
        path = root/'res/font'/f'{family}_{suffix}.ttf'
        font = TTFont(path); old_order = list(font.getGlyphOrder()); old_map = dict(font.getBestCmap())
        old_outlines = {n: font['glyf'][n].compile(font['glyf']) for n in old_order}
        old_metrics = dict(font['hmtx'].metrics)
        missing = required - set(old_map)
        if not missing: continue
        extra = TTFont(original)
        assert extra['head'].unitsPerEm == font['head'].unitsPerEm
        worker = subset.Subsetter(options=subset.Options()); worker.populate(unicodes=missing); worker.subset(extra)
        extra = instantiateVariableFont(extra, {'wght':weight}, inplace=True)
        assert missing <= set(extra.getBestCmap())
        mapping = {n:'quota423_'+n for n in extra.getGlyphOrder()}
        font.setGlyphOrder(old_order + list(mapping.values()))
        for name in extra.getGlyphOrder():
            glyph = deepcopy(extra['glyf'][name])
            if glyph.isComposite():
                for component in glyph.components: component.glyphName = mapping[component.glyphName]
            font['glyf'][mapping[name]] = glyph
            font['hmtx'].metrics[mapping[name]] = extra['hmtx'].metrics[name]
            if 'vmtx' in font and 'vmtx' in extra:
                font['vmtx'].metrics[mapping[name]] = extra['vmtx'].metrics[name]
        for table in font['cmap'].tables:
            if table.isUnicode():
                for code in missing: table.cmap[code] = mapping[extra.getBestCmap()[code]]
        font.save(path)
        current = TTFont(path)
        assert current.getGlyphOrder()[:len(old_order)] == old_order
        for code, name in old_map.items(): assert current.getBestCmap()[code] == name
        for name in old_order:
            assert current['hmtx'][name] == old_metrics[name]
            assert current['glyf'][name].compile(current['glyf']) == old_outlines[name], name
        results.append({'font':path.name,'added':''.join(map(chr,sorted(missing))),
                        'preservedGlyphs':len(old_order),'sourceSHA256':hashlib.sha256(original.read_bytes()).hexdigest()})
        print('PASS append glyphs', path.name, ''.join(map(chr,sorted(missing))), 'preserved',len(old_order))
(root/'docs/v0423/font-extension.json').write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')
