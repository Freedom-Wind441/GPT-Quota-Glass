"""Actual probe code and real child processes; replace only Android executable path and Build/Looper."""
from pathlib import Path
import subprocess, shutil, os, json, sys

root=Path(__file__).resolve().parents[2]
work=root/'build/v0419-probe'
shutil.rmtree(work,ignore_errors=True)
pkg=work/'src/com/shwan/quotaglass';pkg.mkdir(parents=True)
android=work/'src/android/os';android.mkdir(parents=True)
(android/'Build.java').write_text('package android.os;public class Build {public static String BRAND="OnePlus",MANUFACTURER="OnePlus",MODEL="PLK110",DISPLAY="PLK110_17.0.0.100(CN01)";public static class VERSION {public static int SDK_INT=37;}}', encoding="utf-8")
(android/'Handler.java').write_text('package android.os;public class Handler {public Handler(Looper l){}public boolean post(Runnable r){r.run();return true;}}', encoding="utf-8")
(android/'Looper.java').write_text('package android.os;public class Looper {public static Looper getMainLooper(){return new Looper();}}', encoding="utf-8")
command=work/'getprop-fixture'
command.write_text('''#!/bin/sh
if [ "$PROBE_MODE" = failed ]; then exit 1; fi
if [ "$PROBE_MODE" = optional_error ] && [ "$1" = ro.oxygen.version ]; then
  echo 'Access denied finding property ro.oxygen.version' >&2; exit 1
fi
if [ "$PROBE_MODE" = stderr ] && [ "$1" = ro.oxygen.version ]; then
  echo 'Access denied finding property ro.oxygen.version' >&2
fi
if [ "$PROBE_MODE" = slow ]; then /bin/sleep 0.12; fi
case "$1" in
  ro.build.version.oplusrom) echo V17.0;;
  ro.vendor.oplus.regionmark) echo CN;;
  ro.rom.version) if [ "$PROBE_MODE" = oxygen ]; then echo OxygenOS; else echo ''; fi;;
  *) echo '';;
esac
''', encoding="utf-8")
command.chmod(0o700)
for name in ['DeviceCapabilities','DeviceProfile']:
 text=(root/f'src/com/shwan/quotaglass/{name}.java').read_text(encoding="utf-8")
 if name=='DeviceCapabilities':
  assert text.count('"/system/bin/getprop"')==1
  text=text.replace('"/system/bin/getprop"',json.dumps(str(command)))
 (pkg/f'{name}.java').write_text(text, encoding="utf-8")
(pkg/'ProbeProcessTest.java').write_text('''package com.shwan.quotaglass;
public class ProbeProcessTest {
 public static void main(String[] args)throws Exception {
  long start=System.nanoTime(); DeviceProfile initial=DeviceCapabilities.current();
  if(System.nanoTime()-start>500000000L)throw new AssertionError("foreground blocks");
  if(initial.system!=DeviceProfile.SystemFamily.UNKNOWN)throw new AssertionError("initial unsupported evidence");
  long deadline=System.nanoTime()+15000000000L; boolean running;
  do {running=false;for(Thread t:Thread.getAllStackTraces().keySet())
   if(t.getName().equals("quota-device-profile")&&t.isAlive())running=true;
   if(running)Thread.sleep(5);
  }while(running&&System.nanoTime()<deadline);
  if(running)throw new AssertionError("probe exceeded bound");
  DeviceProfile actual=DeviceCapabilities.current();
  if(!actual.system.name().equals(args[0]))throw new AssertionError("expected "+args[0]+" but "+actual.system);
  if(actual.fluidCloudSupported()!=args[0].equals("COLOR_OS"))throw new AssertionError("surface eligibility");
  for(int i=0;i<1000;i++)if(DeviceCapabilities.current()!=actual)throw new AssertionError("cache unstable");
  System.out.println("PASS real subprocess probe "+System.getenv("PROBE_MODE")+" => "+actual.system);
 }
}
''', encoding="utf-8")
out=work/'classes';out.mkdir()
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(out),*map(str,(work/'src').rglob('*.java'))],check=True)
results=[]
for mode,expected in [('normal','COLOR_OS'),('optional_error','COLOR_OS'),('stderr','COLOR_OS'),('slow','COLOR_OS'),('oxygen','OXYGEN_OS'),('failed','UNKNOWN')]:
 env=dict(os.environ,PROBE_MODE=mode)
 r=subprocess.run(['java','-cp',str(out),'com.shwan.quotaglass.ProbeProcessTest',expected],env=env,text=True,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
 print(r.stdout.strip(),flush=True);results.append({'case':mode,'exit':r.returncode})
(work/'summary.json').write_text(json.dumps(results,indent=2), encoding="utf-8")
if any(r['exit'] for r in results):sys.exit(1)
print('PASS six actual subprocess scenarios; Android Build/Looper replaced, no physical-device evidence')
