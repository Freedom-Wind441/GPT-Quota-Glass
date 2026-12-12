"""Actual record page with deterministic clock substitutions; recorded storage/View queues."""
from pathlib import Path
import subprocess,sys,shutil
root=Path(__file__).resolve().parents[2];baseline='--baseline' in sys.argv
production=(root/'build/v0417-baseline-source' if baseline else root)/'src/com/shwan/quotaglass'
work=root/'build'/('v0417-clock-before' if baseline else 'v0417-clock');shutil.rmtree(work,ignore_errors=True)
pkg=work/'src/com/shwan/quotaglass';pkg.mkdir(parents=True)
(pkg/'QuotaRecordsPage.java').write_text((production/'QuotaRecordsPage.java').read_text(encoding="utf-8").replace('System.currentTimeMillis()','AuditClock.now').replace('ZoneId.systemDefault()','AuditClock.zone'), encoding="utf-8")
(pkg/'AuditClock.java').write_text('package com.shwan.quotaglass;class AuditClock {static long now=java.time.Instant.parse("2026-10-15T23:59:00Z").toEpochMilli();static java.time.ZoneId zone=java.time.ZoneId.of("UTC");}', encoding="utf-8")
(pkg/'QuotaHistoryStore.java').write_text('''package com.shwan.quotaglass;import java.util.*;import com.shwan.quotaglass.core.*;
class QuotaHistoryStore {static final String ACCOUNT="history_account_key";static int reads;static boolean fail;
static void execute(Runnable r){r.run();}static List<QuotaHistory.Sample> load(android.content.Context c,long from){reads++;if(fail)throw new IllegalStateException("storage fixture");return Collections.emptyList();}static String currentAccount(android.content.Context c){return "test";}}
''', encoding="utf-8")
(pkg/'ClockAudit.java').write_text('''package com.shwan.quotaglass;import android.view.*;import android.widget.*;import java.lang.reflect.*;import com.shwan.quotaglass.core.*;
public class ClockAudit {static int checks,failures;static void check(boolean b,String s){checks++;if(!b)failures++;System.out.println((b?"PASS ":"FAIL ")+s);}static QuotaHistory.Series series(QuotaRecordsPage p)throws Exception{Field f=QuotaRecordsPage.class.getDeclaredField("series");f.setAccessible(true);return (QuotaHistory.Series)f.get(p);}static void tick(View v)throws Exception{try{Method m=QuotaRecordsPage.class.getDeclaredMethod("refreshClock",View.class);m.invoke(null,v);}catch(NoSuchMethodException old){}}
public static void main(String[] args)throws Exception {MainActivity a=new MainActivity();QuotaRecordsPage p=new QuotaRecordsPage(a,false);LinearLayout root=new LinearLayout(a);root.addView(p);p.onAttachedToWindow();View.drain();check(series(p)!=null&&QuotaHistoryStore.reads==1,"initial attached page loads once");tick(root);tick(root);check(QuotaHistoryStore.reads==1,"same-day ticks issue no storage I/O");
AuditClock.now+=120000;tick(root);tick(root);check(QuotaHistoryStore.reads==2,"midnight causes one request while result is pending");View.drain();check(series(p).now==AuditClock.now,"new day is committed to the chart model");tick(root);check(QuotaHistoryStore.reads==2,"new-day result stops further reloads");
AuditClock.zone=java.time.ZoneId.of("Asia/Shanghai");tick(root);View.drain();check(QuotaHistoryStore.reads==3,"time-zone change reloads even on the same calendar day");
AuditClock.now+=86400000;QuotaHistoryStore.fail=true;tick(root);View.drain();int failed=QuotaHistoryStore.reads;QuotaHistoryStore.fail=false;tick(root);View.drain();check(QuotaHistoryStore.reads==failed+1&&series(p).now==AuditClock.now,"failed rollover load can retry on the next foreground tick");
AuditClock.now+=86400000;tick(root);long previous=series(p).now;p.onDetachedFromWindow();View.drain();check(series(p).now==previous,"detached page rejects queued result");p.onAttachedToWindow();View.drain();check(series(p).now==AuditClock.now,"reattach loads the current date");
System.out.println("RESULT "+checks+" checks, "+failures+" failures");if(args.length==0&&failures>0)throw new AssertionError();if(args.length>0&&failures<3)throw new AssertionError("baseline defects not reproduced");}}
''', encoding="utf-8")
cp=str(root/'build/records-ui-host')+':'+str(root.parent/'toolchain/json.jar')
classes=work/'classes';classes.mkdir()
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-classpath',cp,'-d',str(classes),*map(str,pkg.glob('*.java'))],check=True)
subprocess.run(['java','-cp',str(classes)+':'+cp,'com.shwan.quotaglass.ClockAudit',*(['baseline'] if baseline else [])],check=True)
