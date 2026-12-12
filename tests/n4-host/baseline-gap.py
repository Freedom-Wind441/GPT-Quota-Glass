from pathlib import Path
import subprocess, sys
root=Path(__file__).resolve().parents[2];baseline=Path(sys.argv[1]) if len(sys.argv)>1 else root.parents[1]/'stage2-baseline/GPT-Quota-Glass-V0.41.0'
probe=root/'build/GapProbe.java';probe.write_text('''import com.shwan.quotaglass.core.*;import java.util.*;
public class GapProbe {static long now=2000000000L,reset=now+18000000L;static void sample(ConsumptionMonitor.State s,double v){now+=300000;ConsumptionMonitor.observe(s,Arrays.asList(new QuotaSnapshot.Period("a",OptionalLong.of(18000),OptionalDouble.of(v),OptionalLong.of(reset),OptionalLong.of(now),QuotaSnapshot.State.KNOWN,QuotaSnapshot.Source.ACCOUNT_API,QuotaSnapshot.Freshness.FRESH)),now);}
public static void main(String[]args){ConsumptionMonitor.State s=new ConsumptionMonitor.State();sample(s,.9);sample(s,.89);ConsumptionMonitor.posted(s,ConsumptionMonitor.candidates(s,5,now),now);sample(s,.88);ConsumptionMonitor.failure(s,QuotaSnapshot.Error.NETWORK,now,0);sample(s,.86);System.out.println(s.windows.get("a").reported);}}
''', encoding="utf-8")
for label,source,expected in [('V0.41.0',baseline,'.86'),('V0.41.1',root,'.89')]:
 out=root/'build'/('gap-'+label);out.mkdir(exist_ok=True)
 subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(out),str(source/'src/com/shwan/quotaglass/core/QuotaSnapshot.java'),str(source/'src/com/shwan/quotaglass/core/ConsumptionMonitor.java'),str(probe)],check=True)
 value=subprocess.check_output(['java','-cp',str(out),'GapProbe'],text=True).strip();assert abs(float(value)-float(expected))<1e-9,value
 print(label+': recovery baseline '+value+'; '+('unannounced cumulative decline discarded (reproduced)' if label=='V0.41.0' else 'unannounced cumulative decline retained (corrected)'))
