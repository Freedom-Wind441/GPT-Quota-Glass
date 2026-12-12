from pathlib import Path
import subprocess
root=Path(__file__).resolve().parents[2]
cp=':'.join(map(str,[root/'build/n4-host',root/'build/architecture-host',root.parent/'toolchain/json.jar']))
out=root/'build/v0414-host';out.mkdir(exist_ok=True)
sources=[root/'src/com/shwan/quotaglass'/f'{n}.java' for n in ['QueryClient','UiQueryTask','MonitorRuntime','MonitorDiagnostics','core/ConsumptionMonitor']]+[root/'tests/v0414-host/RetryTest.java']
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-classpath',cp,'-d',str(out),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(out)+':'+cp,'com.shwan.quotaglass.RetryTest'],check=True)
