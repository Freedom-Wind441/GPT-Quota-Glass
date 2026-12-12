from pathlib import Path
import subprocess,sys
root=Path(__file__).resolve().parents[2];baseline=Path(sys.argv[1]) if len(sys.argv)>1 else root.parents[1]/'stage3-baseline/GPT-Quota-Glass-V0.41.1'
cp=str(root/'build/n4-host')+':'+str(root/'build/architecture-host')+':'+str(root.parent/'toolchain/json.jar')
probe=root/'build/Stage3Probe.java';probe.write_text('''package com.shwan.quotaglass;
import java.security.*;import org.json.*;import com.shwan.quotaglass.core.*;
public class Stage3Probe {public static void main(String[]args)throws Exception {
Security.addProvider(new HostSafety.Provider());MainActivity c=new MainActivity();N4PlatformTest.setup(c);long cycle=MonitorRuntime.now()+18000000L;N4PlatformTest.accepted(c,.8,.9,cycle);
JSONObject state=new JSONObject(Store.p(c).getString(MonitorRuntime.STATE,"{}"));long saved=state.getLong("saved");state.put("saved",saved+3600000L).put("retry",saved+4500000L);Store.p(c).edit().putString(MonitorRuntime.STATE,state.toString()).apply();System.out.println("future_retry="+(MonitorRuntime.blockedUntil(c)>MonitorRuntime.now()));
N4PlatformTest.setup(c);cycle=MonitorRuntime.now()+18000000L;N4PlatformTest.accepted(c,.8,.9,cycle);N4PlatformTest.tick(5);int before=ScheduleReceiver.replans;android.app.Notification.failBuilder=true;boolean threw=false;try{N4PlatformTest.accepted(c,.79,.9,cycle);}catch(RuntimeException expected){threw=true;}android.app.Notification.failBuilder=false;
System.out.println("builder_throws="+threw+",replans="+(ScheduleReceiver.replans-before));}}
''', encoding="utf-8")
for label,source,expected in [('V0.41.1',baseline,'future_retry=false\nbuilder_throws=true,replans=0'),('V0.41.2',root,'future_retry=true\nbuilder_throws=false,replans=1')]:
 out=root/'build'/('stage3-'+label);out.mkdir(exist_ok=True)
 subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-classpath',cp,'-d',str(out),str(source/'src/com/shwan/quotaglass/MonitorRuntime.java'),str(source/'src/com/shwan/quotaglass/ConsumptionAlerts.java'),str(probe)],check=True)
 value=subprocess.check_output(['java','-cp',str(out)+':'+cp,'com.shwan.quotaglass.Stage3Probe'],text=True).strip();assert value==expected,value;print(label+':\n'+value)
