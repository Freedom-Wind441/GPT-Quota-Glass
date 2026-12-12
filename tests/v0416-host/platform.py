from pathlib import Path
import subprocess
root=Path(__file__).resolve().parents[2]
cp=':'.join(map(str,[root/'build/n4-host',root/'build/architecture-host',root.parent/'toolchain/json.jar']))
out=root/'build/v0416-platform';out.mkdir(exist_ok=True)
sources=[root/'src/com/shwan/quotaglass/MonitorRuntime.java',root/'src/com/shwan/quotaglass/QueryClient.java',root/'tests/v0416-host/CoordinationTest.java']
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-classpath',cp,'-d',str(out),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(out)+':'+cp,'com.shwan.quotaglass.CoordinationTest'],check=True)
