"""One version source: Manifest. README badges are generated, then checked by every build."""
from pathlib import Path
import argparse,re,xml.etree.ElementTree as ET
ROOT=Path(__file__).resolve().parents[1];A='{http://schemas.android.com/apk/res/android}'
def sync(write=False):
 manifest=ET.parse(ROOT/'AndroidManifest.xml').getroot();version=manifest.get(A+'versionName');code=manifest.get(A+'versionCode')
 labels={'README.md':f'Current candidate: **V{version} / {code}** · `com.shwan.quotaglass` · Android 12+ (API 31–36).','README.zh-CN.md':f'当前候选：**V{version} / {code}** · `com.shwan.quotaglass` · Android 12 起（API31–36）。'}
 for name,label in labels.items():
  path=ROOT/name;source=path.read_text(encoding='utf-8');pattern=r'<!-- version:start -->\n.*?\n<!-- version:end -->';replacement='<!-- version:start -->\n'+label+'\n<!-- version:end -->';updated,count=re.subn(pattern,replacement,source,flags=re.S)
  assert count==1,'Missing version badge: '+name
  if write:path.write_text(updated,encoding='utf-8')
  elif updated!=source:raise SystemExit('README version drift: '+name)
 print('PASS Manifest/README version '+version+'/'+code)
if __name__=='__main__':
 parser=argparse.ArgumentParser();parser.add_argument('--write',action='store_true');parser.add_argument('--check',action='store_true');sync(parser.parse_args().write)
