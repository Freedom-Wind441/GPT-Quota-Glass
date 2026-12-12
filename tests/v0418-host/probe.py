"""Run the actual asynchronous transport where Android getprop is absent; never starts ADB/root."""
from pathlib import Path
import subprocess,shutil
root=Path(__file__).resolve().parents[2]
work=root/'build/v0418-probe';shutil.rmtree(work,ignore_errors=True)
base=work/'src';pkg=base/'com/shwan/quotaglass';pkg.mkdir(parents=True)
p=base/'android/os/Build.java';p.parent.mkdir(parents=True)
p.write_text('package android.os;public class Build {public static String BRAND="OnePlus",MANUFACTURER="OnePlus",MODEL="HOST",DISPLAY="ColorOS 17";public static class VERSION {public static int SDK_INT=37;}}', encoding="utf-8")
(pkg/'ProbeTest.java').write_text('''package com.shwan.quotaglass;public class ProbeTest {
public static void main(String[] args)throws Exception{
if(new java.io.File("/system/bin/getprop").exists())throw new AssertionError("requires explicit missing-command fixture");
long start=System.nanoTime();DeviceProfile p=DeviceCapabilities.current();
if(System.nanoTime()-start>500000000L)throw new AssertionError("foreground probe blocked");
if(p.system!=DeviceProfile.SystemFamily.UNKNOWN)throw new AssertionError("unverified initial profile became supported");
long until=System.nanoTime()+2000000000L;boolean running;
do{running=false;for(Thread t:Thread.getAllStackTraces().keySet())if(t.getName().equals("quota-device-profile")&&t.isAlive())running=true;if(running)Thread.yield();}while(running&&System.nanoTime()<until);
if(running)throw new AssertionError("probe did not finish");
if(DeviceCapabilities.current().system!=DeviceProfile.SystemFamily.UNKNOWN)throw new AssertionError("missing evidence became supported");
for(int i=0;i<1000;i++)if(DeviceCapabilities.current()!=DeviceCapabilities.current())throw new AssertionError("cache unstable");
System.out.println("PASS actual probe: nonblocking caller, bounded missing-command failure, conservative UNKNOWN and cached reuse; host only");}}
''', encoding="utf-8")
cp=str(root/'build/architecture-host')
sources=list(base.rglob('*.java'))+[root/'src/com/shwan/quotaglass'/f'{n}.java' for n in ['DeviceCapabilities','DeviceProfile']]
out=work/'classes';out.mkdir()
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-classpath',cp,'-d',str(out),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(out)+':'+cp,'com.shwan.quotaglass.ProbeTest'],check=True)
