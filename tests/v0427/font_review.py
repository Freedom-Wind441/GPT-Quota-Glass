"""Second chart measurement route: bundled font hmtx advances, not native shaping."""
from pathlib import Path
import os
import subprocess
root = Path(__file__).resolve().parents[2]
os.chdir(root)
base = root / 'build/v0427-ui'
output = root / 'build/v0427-font-review'
source = root / 'build/v0427-font-review-src/android/graphics/Paint.java'
source.parent.mkdir(parents=True, exist_ok=True)
output.mkdir(parents=True, exist_ok=True)
text = Path('build/v0420-ui-src/android/graphics/Paint.java').read_text(encoding="utf-8").replace(
    'return s.length()*size*.6f;',
    'float n=0;for(char c:s.toCharArray())n+=HostGlyphs.advance(c,false)*size;return n;')
source.write_text(text, encoding="utf-8")
classpath = str(base) + os.pathsep + str(Path(os.environ['JSON_JAR']).resolve())
with Path('docs/v0427/font-review.log').open('w', encoding="utf-8") as log:
    subprocess.run(['java', 'com.sun.tools.javac.Main', '--release', '8', '-cp', classpath,
                    '-d', str(output), str(source)], check=True, stdout=log, stderr=subprocess.STDOUT)
    subprocess.run(['java', '-cp', str(output) + os.pathsep + classpath,
                    'com.shwan.quotaglass.ChartLinkTest'], check=True, stdout=log, stderr=subprocess.STDOUT)
print('PASS chart review with bundled-font advance widths')
