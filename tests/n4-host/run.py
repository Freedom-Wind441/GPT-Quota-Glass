from pathlib import Path
import subprocess,shutil
root=Path(__file__).resolve().parents[2]
out=root/'build/n4-host';shutil.rmtree(out,ignore_errors=True);out.mkdir(parents=True,exist_ok=True)
base=root/'build/n4-host-src/com/shwan/quotaglass';base.mkdir(parents=True,exist_ok=True)
(base/'ScheduleReceiver.java').write_text('''package com.shwan.quotaglass;
final class ScheduleReceiver {
 static int replans;
 static int interval(android.content.Context c){return com.shwan.quotaglass.core.RefreshPolicy.intervalMinutes(Store.p(c).getInt("interval",15));}
 static boolean enabled(android.content.Context c){return Store.p(c).getBoolean("poll",false)&&Store.p(c).getBoolean("setup",false)&&Vault.connected(c);}
 static void completed(android.content.Context c){replans++;}
}
''', encoding="utf-8")
(base/'QuotaHistoryStore.java').write_text('''package com.shwan.quotaglass;
final class QuotaHistoryStore {
 static final String ACCOUNT="history_account_key";
 static String currentAccount(android.content.Context c){String k=Store.p(c).getString(ACCOUNT,"");if(k.isEmpty()){k=java.util.UUID.randomUUID().toString();Store.p(c).edit().putString(ACCOUNT,k).apply();}return k;}
 static void record(android.content.Context c,java.util.List<com.shwan.quotaglass.core.QuotaSnapshot.Period> values,long at,boolean failed,boolean both){}
 static void accountChanged(android.content.Context c){}
}
''', encoding="utf-8")
sources=list(base.glob('*.java'))+[root/'src/com/shwan/quotaglass'/f for f in ['MonitorRuntime.java','ConsumptionAlerts.java','MonitorDiagnostics.java','core/ConsumptionMonitor.java','core/PeriodicBroadcast.java','core/ExhaustionWait.java','QuotaRecovery.java']]+[root/'tests/n4-host/N4PlatformTest.java',root/'tests/n4-host/ExhaustionTest.java']
cp=str(root/'build/architecture-host')+':'+str(root.parent/'toolchain/json.jar')
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-classpath',cp,'-d',str(out),*[str(p) for p in sources]],check=True)
subprocess.run(['java','-cp',str(out)+':'+cp,'com.shwan.quotaglass.N4PlatformTest'],check=True)

subprocess.run(['java','-cp',str(out)+':'+cp,'com.shwan.quotaglass.ExhaustionTest'],check=True)
