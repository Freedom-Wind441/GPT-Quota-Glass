"""Explicit version change after code checks. Signing and artifact validation remain separate."""
from pathlib import Path
import re,sys
import version_docs
version,code=sys.argv[1:];assert re.fullmatch(r'\d+\.\d+\.\d+',version)and int(code)>0
path=Path(__file__).resolve().parents[1]/'AndroidManifest.xml';text=path.read_text(encoding='utf-8')
text=re.sub(r'android:versionName="[^"]+"','android:versionName="'+version+'"',text,count=1)
text=re.sub(r'android:versionCode="\d+"','android:versionCode="'+code+'"',text,count=1)
path.write_text(text,encoding='utf-8');version_docs.sync(True)
