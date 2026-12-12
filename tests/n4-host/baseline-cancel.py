from pathlib import Path
import subprocess, sys
root=Path(__file__).resolve().parents[2];baseline=Path(sys.argv[1]) if len(sys.argv)>1 else root.parents[1]/'stage2-baseline/GPT-Quota-Glass-V0.41.0';cp=str(root/'build/n4-host')+':'+str(root/'build/architecture-host')+':'+str(root.parent/'toolchain/json.jar')
probe=root/'build/CancelProbe.java';probe.write_text('''package com.shwan.quotaglass;
import java.security.*;import java.net.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;import com.shwan.quotaglass.repository.*;
public class CancelProbe {public static void main(String[]args)throws Exception{
Security.addProvider(new HostSafety.Provider());URL.setURLStreamHandlerFactory(protocol->"https".equals(protocol)?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new SafetyRegression.Connection(u);}}:null);
MainActivity c=new MainActivity();N4PlatformTest.setup(c);SafetyRegression.paths.clear();AtomicBoolean allowed=new AtomicBoolean(true);QuotaRepository.Receipt[] results=new QuotaRepository.Receipt[2];Thread job=new Thread(()->results[0]=QueryClient.queryIf(c,false,allowed::get)),manual=new Thread(()->results[1]=QueryClient.query(c,false));
synchronized(QueryClient.LOCK){job.start();long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);while(job.getState()!=Thread.State.BLOCKED&&System.nanoTime()<limit)Thread.yield();if(job.getState()!=Thread.State.BLOCKED)throw new AssertionError("leader not blocked");manual.start();limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);while(manual.getState()!=Thread.State.WAITING&&System.nanoTime()<limit)Thread.yield();if(manual.getState()!=Thread.State.WAITING)throw new AssertionError("follower not joined");allowed.set(false);}
job.join(3000);manual.join(3000);if(job.isAlive()||manual.isAlive())throw new AssertionError("timeout");System.out.println("manual="+(results[1]!=null)+",fetches="+SafetyRegression.paths.size());}}
''', encoding="utf-8")
for label,source,expected in [('V0.41.0',baseline,'manual=false,fetches=0'),('V0.41.1',root,'manual=true,fetches=1')]:
 out=root/'build'/('cancel-'+label);out.mkdir(exist_ok=True)
 subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-classpath',cp,'-d',str(out),str(source/'src/com/shwan/quotaglass/QueryClient.java'),str(probe)],check=True)
 value=subprocess.check_output(['java','-cp',str(out)+':'+cp,'com.shwan.quotaglass.CancelProbe'],text=True).strip();assert value==expected,value;print(label+': '+value)
