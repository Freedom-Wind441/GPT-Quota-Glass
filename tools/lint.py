"""Run identical Java formatting/style/architecture gates locally and in CI."""
from pathlib import Path
import os,subprocess,sys
ROOT=Path(__file__).resolve().parents[1];os.chdir(ROOT)
files=sorted((ROOT/'src').rglob('*.java'))
formatter=Path(os.environ.get('GJF_JAR',ROOT.parent/'google-java-format.jar'))
checkstyle=Path(os.environ.get('CHECKSTYLE_JAR',ROOT.parent/'checkstyle.jar'))
for file in (formatter,checkstyle):
 if not file.is_file():raise SystemExit('Missing lint dependency: '+str(file))
subprocess.run(['java','-jar',str(formatter),'--aosp','--dry-run','--set-exit-if-changed',*map(str,files)],check=True)
subprocess.run(['java','-jar',str(checkstyle),'-c','config/checkstyle.xml',*map(str,files)],check=True)
subprocess.run([sys.executable,'-X','utf8','tests/check_boundaries.py'],check=True)
print('PASS format, Checkstyle and architecture ownership')
