package com.shwan.quotaglass;

import android.content.*;
import com.shwan.quotaglass.core.*;
import com.shwan.quotaglass.repository.QuotaRepository;
import com.shwan.quotaglass.data.LegacyQuotaMapper;
import java.util.*;
import java.util.concurrent.*;
import java.nio.file.*;
import java.io.*;

public class StorageTest {
    static int count;

    static void check(boolean good, String why) {
        count++;
        if (!good) throw new AssertionError(why);
    }

    static void drain() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        QuotaHistoryStore.execute(done::countDown);
        check(done.await(10, TimeUnit.SECONDS), "ordered worker completes");
    }

    static QuotaSnapshot.Period p(int slot, long at, double remaining) {
        return new QuotaSnapshot.Period(
                LegacyQuotaMapper.id(slot),
                OptionalLong.of(slot == 1 ? 18000 : 604800),
                OptionalDouble.of(remaining),
                OptionalLong.of(at + (slot == 1 ? 18000 : 604800) * 1000L),
                OptionalLong.of(at),
                QuotaSnapshot.State.KNOWN,
                QuotaSnapshot.Source.ACCOUNT_API,
                QuotaSnapshot.Freshness.FRESH);
    }

    static QuotaRepository.Batch batch(Context c, List<QuotaSnapshot.Period> periods) {
        return new QuotaRepository.Batch("openai:codex:", periods, Store.snapshot(c, System.currentTimeMillis()).account);
    }
    public static void main(String[] args) throws Exception {
        try {
            Context c = new Context();
            long now = System.currentTimeMillis();
            Store.p(c)
                    .edit()
                    .putString("session", "test-account-A")
                    .putInt("theme_seed", 123)
                    .apply();
            AndroidQuotaCache cache = new AndroidQuotaCache(c);
            long epoch = cache.generation();
            QuotaRepository.Batch batch =
                    batch(c, Arrays.asList(p(1, now, .8), p(2, now, .9)));
            check(
                    cache.commit(epoch, batch, QuotaSnapshot.Error.NONE, now) != null,
                    "production cache commits");
            drain();
            List<QuotaHistory.Sample> data = QuotaHistoryStore.load(c, now - 1000);
            check(data.size() == 2, "both actual committed periods recorded");
            Store.p(c).edit().putString(MonitorRuntime.STATE,"new-account-monitor").apply();
            QuotaHistoryStore.accountChanged(c); drain();
            check(Store.p(c).contains(MonitorRuntime.STATE),"queued account history cleanup cannot reset new monitor state");
            // Owner transition does not remove the same partition's rows.
            check(QuotaHistoryStore.load(c,0).size()==2, "owner notification preserves history");
            cache.commit(epoch,batch,QuotaSnapshot.Error.NONE,now); drain();
            data=QuotaHistoryStore.load(c,now-1000);
            check(data.get(0).remaining == .8, "exact incoming ratio survives SQLite roundtrip");
            check(
                    QuotaHistoryStore.stats(c).records == 2,
                    "storage count reflects persisted observations");
            check(QuotaHistoryStore.stats(c).historyBytes > 0, "database size measured");
            // Same observation is idempotent. A failed attempt is a gap, not a duplicate old value.
            cache.commit(epoch, batch, QuotaSnapshot.Error.NONE, now);
            drain();
            check(QuotaHistoryStore.load(c, 0).size() == 2, "same timestamp not duplicated");
            cache.commit(epoch, null, QuotaSnapshot.Error.NETWORK, now + 1);
            drain();
            data = QuotaHistoryStore.load(c, 0);
            check(data.size() == 4, "failed attempt records two gaps");
            check(
                    !data.get(2).known() && !data.get(3).known(),
                    "failure never records last known quota as fresh");
            check(Store.value(c, 1).startsWith("80"), "failure still preserves live cache");
            cache.commit(
                    epoch,
                    batch(c, Collections.singletonList(p(1, now + 2, .7))),
                    QuotaSnapshot.Error.NONE,
                    now + 2);
            drain();
            data = QuotaHistoryStore.load(c, now + 2);
            check(data.size() == 4, "preceding observation plus new data for each period");
            check(!data.get(data.size() - 1).known(), "missing API period stored as gap");
            Store.save(c, 1, 65, "手动记录");
            drain();
            data = QuotaHistoryStore.load(c, 0);
            check(
                    data.stream()
                            .anyMatch(
                                    s ->
                                            s.source == QuotaSnapshot.Source.MANUAL
                                                    && s.remaining == .65),
                    "manual committed value enters history");
            int before = data.size();
            Store.save(c, 3, 20, "手动记录");
            drain();
            check(
                    QuotaHistoryStore.load(c, 0).size() == before,
                    "monthly manual scope is not a third history quota");
            // Reject an already-started result after account change, even before UI opens history.
            Store.p(c).edit().putString("session", "test-account-B").apply();
            check(
                    cache.commit(epoch, batch, QuotaSnapshot.Error.NONE, now + 3) == null,
                    "old epoch rejected before journaling");
            // Account reset removes the persistent partition key and queues deletion.
            Vault.clear(c);
            drain();
            check(QuotaHistoryStore.load(c, 0).isEmpty(), "logout clears history");
            check(Store.p(c).getInt("theme_seed", 0) == 123, "logout preserves theme");
            Store.p(c).edit().putString("session", "test-account-C").apply();
            epoch = cache.generation();
            batch = batch(c, Arrays.asList(p(1, now, .8), p(2, now, .9)));
            cache.commit(epoch, batch, QuotaSnapshot.Error.NONE, now);
            drain();
            check(
                    QuotaHistoryStore.load(c, 0).size() == 2,
                    "new account records only its observations");
            String old = QuotaHistoryStore.currentAccount(c);
            CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
            QuotaHistoryStore.execute(
                    () -> {
                        entered.countDown();
                        try {
                            release.await(5, TimeUnit.SECONDS);
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    });
            check(entered.await(5, TimeUnit.SECONDS), "queued race ready");
            QuotaHistoryStore.record(c, Arrays.asList(p(1, now + 10, .2)), now + 10, false, false);
            synchronized (Vault.class) {
                android.content.SharedPreferences.Editor edit = Store.p(c).edit();
                Store.clearAccount(edit);
                edit.apply();
                QuotaHistoryStore.accountChanged(c);
            }
            release.countDown();
            drain();
            check(!old.equals(QuotaHistoryStore.currentAccount(c)), "account partition changed");
            check(
                    QuotaHistoryStore.load(c, 0).isEmpty(),
                    "queued old write discarded, not resurrected after clear");
            batch = batch(c, Arrays.asList(p(1, now, .8), p(2, now, .9)));
            cache.commit(cache.generation(), batch, QuotaSnapshot.Error.NONE, now);
            drain();
            String key = QuotaHistoryStore.currentAccount(c);
            check(QuotaHistoryStore.clear(c), "explicit clear succeeds");
            check(QuotaHistoryStore.load(c, 0).isEmpty(), "clear releases persisted history");
            check(
                    key.equals(QuotaHistoryStore.currentAccount(c)),
                    "clear history keeps account partition");
            check(Store.value(c, 1).startsWith("80"), "clear history keeps current live quota");
            cache.commit(cache.generation(), batch, QuotaSnapshot.Error.NONE, now);
            drain();
            File sentinel = new File(c.root, "credential-safe");
            Files.write(sentinel.toPath(), new byte[] {1, 2, 3});
            Files.write(new File(c.getCacheDir(), "temporary").toPath(), new byte[300]);
            Files.write(new File(c.getCodeCacheDir(), "compiled").toPath(), new byte[400]);
            File nested = new File(c.getCacheDir(), "nested");
            nested.mkdir();
            Files.write(new File(nested, "temp").toPath(), new byte[2]);
            File outside = Files.createTempDirectory("quota-outside").toFile();
            File protectedFile = new File(outside, "keep");
            Files.write(protectedFile.toPath(), new byte[] {9});
            Files.createSymbolicLink(new File(c.getCacheDir(), "link").toPath(), outside.toPath());
            QuotaHistoryStore.Stats stats = QuotaHistoryStore.stats(c);
            check(stats.cacheBytes == 702, "cache size counts real files and skips links");
            check(QuotaHistoryStore.clearCache(c), "clear temporary cache succeeds");
            check(
                    sentinel.exists() && protectedFile.exists(),
                    "cache clear cannot traverse links or remove non-cache data");
            check(
                    QuotaHistoryStore.stats(c).cacheBytes == 0,
                    "cache clear refreshes accurate size");
            check(
                    QuotaHistoryStore.load(c, 0).size() == 2,
                    "cache clear preserves actual history rows");
            check(
                    Store.p(c).getString("session", "").equals("test-account-C"),
                    "cache clear preserves session");
            check(
                    key.equals(QuotaHistoryStore.currentAccount(c))
                            && Store.p(c).getInt("theme_seed", 0) == 123,
                    "cache clear keeps account and settings");
            // A failed journal transaction must not turn a valid quota query into a network
            // failure.
            android.database.sqlite.SQLiteDatabase.failNextInsert = true;
            check(
                    cache.commit(
                                    cache.generation(),
                                    batch(c, Arrays.asList(p(1, now + 100, .4), p(2, now + 100, .6))),
                                    QuotaSnapshot.Error.NONE,
                                    now + 100)
                            != null,
                    "journal failure does not abort quota commit");
            drain();
            check(
                    Store.p(c).getBoolean("history_storage_error", false),
                    "journal disk failure is visible");
            check(
                    QuotaHistoryStore.load(c, 0).size() == 2,
                    "failed transaction rolls back both new rows and preserves prior records");
            check(
                    Store.value(c, 1).startsWith("40"),
                    "live quota remains available after journal failure");
            cache.commit(cache.generation(), batch, QuotaSnapshot.Error.NONE, now);
            drain();
            check(
                    !Store.p(c).getBoolean("history_storage_error", false),
                    "successful retry clears history error");
            check(QuotaHistoryStore.load(c, 0).size() == 2, "subsequent write recovers");
            QuotaHistoryStore.clear(c);
            // Rolling retention and credentials absence, using the production schema and SQL.
            QuotaHistoryStore.record(
                    c, Arrays.asList(p(1, now - 91 * 86400000L, .3)), now, false, false);
            drain();
            check(QuotaHistoryStore.load(c, 0).isEmpty(), "records older than 90 days removed");
            // Seed one more than the cap with the same real schema; production stats invokes
            // pruning.
            Process seeded =
                    new ProcessBuilder(
                                    "python3",
                                    "tests/history-host/seed_limit.py",
                                    c.getDatabasePath(QuotaHistoryStore.DB).toString(),
                                    "" + now, QuotaHistoryStore.currentAccount(c))
                            .inheritIO()
                            .start();
            check(
                    seeded.waitFor(15, TimeUnit.SECONDS) && seeded.exitValue() == 0,
                    "bounded retention seed ready");
            check(
                    QuotaHistoryStore.stats(c).records == QuotaHistoryStore.MAX_ROWS,
                    "record cap keeps newest 200000 observations");
            byte[] db = Files.readAllBytes(c.getDatabasePath(QuotaHistoryStore.DB).toPath());
            check(
                    !new String(db, java.nio.charset.StandardCharsets.ISO_8859_1)
                            .contains("test-account-C"),
                    "history database contains no session token");
            System.out.println(
                    "PASS production history storage "
                            + count
                            + " assertions; real host SQLite, Android framework adapters replaced");
        } finally {
            java.lang.reflect.Field f = QuotaHistoryStore.class.getDeclaredField("WORKER");
            f.setAccessible(true);
            ExecutorService worker = (ExecutorService) f.get(null);
            worker.shutdown();
            check(worker.awaitTermination(10, TimeUnit.SECONDS), "worker shuts down");
        }
    }
}
