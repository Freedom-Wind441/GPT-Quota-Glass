package com.shwan.quotaglass;
import android.content.Context;
import com.shwan.quotaglass.core.QuotaSnapshot.*;
import java.util.*;
import java.util.concurrent.*;

public final class HistoryPartitionTest {
    static void drain() throws Exception { CountDownLatch d=new CountDownLatch(1);QuotaHistoryStore.execute(d::countDown);if(!d.await(10,TimeUnit.SECONDS))throw new AssertionError("worker"); }
    static Period p(long t,double v) { return new Period("openai:codex:primary",OptionalLong.of(18000),OptionalDouble.of(v),OptionalLong.empty(),OptionalLong.of(t),State.KNOWN,Source.ACCOUNT_API,Freshness.FRESH); }
    static void check(boolean b,String why) { if(!b)throw new AssertionError(why); }
    static void owner(Context c,String key) { Store.p(c).edit().putString(QuotaHistoryStore.ACCOUNT,key).apply(); }
    public static void main(String[] args) throws Exception {
      try {
        Context c=new Context(); long now=System.currentTimeMillis();
        Store.p(c).edit().putString("session","not-a-real-token").apply();
        owner(c,"account-a"); QuotaHistoryStore.record(c,Arrays.asList(p(now,.8)),now,false,false);drain();
        check(QuotaHistoryStore.load(c,0).size()==1,"A written");
        owner(c,"account-b"); QuotaHistoryStore.accountChanged(c);drain();
        check(QuotaHistoryStore.load(c,0).isEmpty(),"B cannot see A");
        QuotaHistoryStore.record(c,Arrays.asList(p(now,.4)),now,false,false);drain();
        owner(c,"account-a"); long staleEpoch=QueryState.generation(c);
        owner(c,"account-b"); check(!QuotaHistoryStore.clearForOwner(c,"account-a",staleEpoch),"stale clear refuses switched account");
        check(QuotaHistoryStore.load(c,0).size()==1,"stale clear preserves current account");
        owner(c,"account-a"); check(QuotaHistoryStore.load(c,0).size()==1 && QuotaHistoryStore.load(c,0).get(0).remaining==.8,"A history survives switch");
        check(QuotaHistoryStore.clear(c),"clear A");
        owner(c,"account-b"); check(QuotaHistoryStore.load(c,0).size()==1 && QuotaHistoryStore.load(c,0).get(0).remaining==.4,"clear A preserves B");
        Context legacy=new Context();
        Store.p(legacy).edit().putString("session","legacy-session").putString(QuotaHistoryStore.ACCOUNT,"legacy-owner").apply();
        String seed="import sqlite3,sys; c=sqlite3.connect(sys.argv[1]); c.executescript(\"CREATE TABLE observations(period TEXT NOT NULL,at INTEGER NOT NULL,reset_at INTEGER NOT NULL,duration INTEGER NOT NULL,remaining REAL,source TEXT NOT NULL,UNIQUE(period,at) ON CONFLICT REPLACE);CREATE TABLE metadata(account_key TEXT NOT NULL);INSERT INTO metadata VALUES ('legacy-owner');INSERT INTO observations VALUES ('openai:codex:primary',CAST(strftime('%s','now') AS INTEGER)*1000,0,18000,0.8,'ACCOUNT_API');PRAGMA user_version=1;\");c.commit()";
        Process seedProcess=new ProcessBuilder("python3","-c",seed,legacy.getDatabasePath(QuotaHistoryStore.DB).getAbsolutePath()).inheritIO().start();
        check(seedProcess.waitFor()==0,"legacy seed");
        check(QuotaHistoryStore.load(legacy,0).size()==1,"legacy rows survive schema upgrade");
        owner(legacy,"other-owner"); check(QuotaHistoryStore.load(legacy,0).isEmpty(),"migrated rows retain legacy owner");
        Context orphan=new Context();Store.p(orphan).edit().putString("session","legacy-session").putString(QuotaHistoryStore.ACCOUNT,"new-owner").apply();
        String orphanSeed=seed.replace("INSERT INTO metadata VALUES ('legacy-owner');", "");
        Process orphanProcess=new ProcessBuilder("python3","-c",orphanSeed,orphan.getDatabasePath(QuotaHistoryStore.DB).getAbsolutePath()).inheritIO().start();
        check(orphanProcess.waitFor()==0,"orphan seed");
        check(QuotaHistoryStore.load(orphan,0).isEmpty(),"unowned legacy record not assigned to current owner");
        Process orphanCheck=new ProcessBuilder("python3","-c","import sqlite3,sys; d=sqlite3.connect(sys.argv[1]); assert d.execute(\"SELECT COUNT(*) FROM observations WHERE account_key='legacy:unknown'\").fetchone()[0]==1",orphan.getDatabasePath(QuotaHistoryStore.DB).getAbsolutePath()).inheritIO().start();
        check(orphanCheck.waitFor()==0,"unowned legacy record remains on disk");
        Context ambiguous=new Context();Store.p(ambiguous).edit().putString("session","legacy-session").putString(QuotaHistoryStore.ACCOUNT,"legacy-owner").apply();
        String ambiguousSeed=seed.replace("INSERT INTO metadata VALUES ('legacy-owner');", "INSERT INTO metadata VALUES ('legacy-owner');INSERT INTO metadata VALUES ('other-owner');");
        Process ambiguousProcess=new ProcessBuilder("python3","-c",ambiguousSeed,ambiguous.getDatabasePath(QuotaHistoryStore.DB).getAbsolutePath()).inheritIO().start();
        check(ambiguousProcess.waitFor()==0,"ambiguous seed");
        check(QuotaHistoryStore.load(ambiguous,0).isEmpty(),"ambiguous legacy owner not assigned to either account");
        Context broken=new Context();Store.p(broken).edit().putString("session","legacy-session").putString(QuotaHistoryStore.ACCOUNT,"new-owner").apply();
        String brokenSeed=orphanSeed.replace("CREATE TABLE metadata(account_key TEXT NOT NULL);", "");
        Process brokenProcess=new ProcessBuilder("python3","-c",brokenSeed,broken.getDatabasePath(QuotaHistoryStore.DB).getAbsolutePath()).inheritIO().start();
        check(brokenProcess.waitFor()==0,"failure seed");boolean failed=false;
        try{QuotaHistoryStore.load(broken,0);}catch(RuntimeException expected){failed=true;}
        check(failed,"broken migration fails closed");
        Process rollbackCheck=new ProcessBuilder("python3","-c","import sqlite3,sys; d=sqlite3.connect(sys.argv[1]); assert d.execute('PRAGMA user_version').fetchone()[0]==1; assert d.execute('SELECT COUNT(*) FROM observations').fetchone()[0]==1",broken.getDatabasePath(QuotaHistoryStore.DB).getAbsolutePath()).inheritIO().start();
        check(rollbackCheck.waitFor()==0,"failed migration rolls back and retains old row");
        System.out.println("PASS account history isolation and scoped clear");
      } finally { java.lang.reflect.Field f=QuotaHistoryStore.class.getDeclaredField("WORKER");f.setAccessible(true);((ExecutorService)f.get(null)).shutdown(); }
    }
}
