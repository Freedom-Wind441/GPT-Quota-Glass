from pathlib import Path
import os,subprocess,shutil
root=Path(__file__).resolve().parents[2];os.chdir(root)
subprocess.run(['bash','tests/architecture-host/run.sh'],check=True)
out=root/'build/frame-host';shutil.rmtree(out,ignore_errors=True);out.mkdir()
json=Path(os.environ.get('JSON_JAR',root.parent/'toolchain/json.jar')).resolve();cp=os.pathsep.join(map(str,[root/'build/architecture-host',json]))
subprocess.run(['javac','-Xlint:-options','--release','8','-encoding','UTF-8','-cp',cp,'-d',str(out),'src/com/shwan/quotaglass/QuotaRevision.java','tests/frame/FrameContract.java'],check=True)
subprocess.run(['java','-cp',str(out)+os.pathsep+cp,'com.shwan.quotaglass.FrameContract'],check=True)
