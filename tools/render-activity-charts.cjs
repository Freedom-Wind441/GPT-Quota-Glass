// Replay the production chart's captured Canvas commands; this is not an Android screenshot.
const fs = require('fs');
const path = require('path');
const sharp = require('sharp');
const root = path.resolve(__dirname, '..');
const escape = text => String(text).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/"/g,'&quot;');
const color = value => '#' + ((value >>> 0) & 0xffffff).toString(16).padStart(6,'0');
function replay(file) {
  return JSON.parse(fs.readFileSync(path.join(root,'docs/v0423/chart-commands',file),'utf8')).map(c => {
    const a=c.args, fill=color(c.color);
    if(c.kind==='line') return `<line x1="${a[0]}" y1="${a[1]}" x2="${a[2]}" y2="${a[3]}" stroke="${fill}" stroke-width="${c.stroke}"/>`;
    if(c.kind==='circle') return `<circle cx="${a[0]}" cy="${a[1]}" r="${a[2]}" fill="${fill}"/>`;
    if(c.kind==='selection') return `<rect x="${a[0]}" y="${a[1]}" width="${a[2]-a[0]}" height="${a[3]-a[1]}" rx="${a[4]}" fill="${fill}"/>`;
    if(c.kind==='text') return `<text x="${a[1]}" y="${a[2]}" fill="${fill}" font-size="${c.size}" text-anchor="${c.align==='RIGHT'?'end':c.align==='CENTER'?'middle':'start'}">${escape(a[0])}</text>`;
    throw new Error('Unknown Canvas command: '+c.kind);
  }).join('\n');
}
const svg=`<svg xmlns="http://www.w3.org/2000/svg" width="650" height="560" viewBox="0 0 650 560"><rect width="650" height="560" fill="white"/><g font-family="Arial,sans-serif"><text x="16" y="22" fill="#191919" font-size="13">Host Canvas replay: daily 7 / 30 days; synthetic values</text><text x="16" y="44" fill="#191919" font-size="12">360px / 1x type</text><text x="394" y="44" fill="#191919" font-size="12">240px / 2x type</text><g transform="translate(8,55)">${replay('daily-7-360-1.0.json')}</g><g transform="translate(394,55)">${replay('daily-7-240-2.0.json')}</g><g transform="translate(8,310)">${replay('daily-30-360-1.0.json')}</g><g transform="translate(394,310)">${replay('daily-30-240-2.0.json')}</g></g></svg>`;
const out=path.join(root,'docs/v0423/daily-chart-replay.svg');fs.writeFileSync(out,svg);
sharp(Buffer.from(svg)).resize(1300,1120).png().toFile(path.join(root,'docs/v0423/daily-chart-replay.png')).then(()=>process.stdout.write('Rendered production chart command replay (not Android rendering)\n'));
