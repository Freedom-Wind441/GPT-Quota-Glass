package com.shwan.quotaglass;

import android.content.ContentValues;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.shwan.quotaglass.core.QuotaHistory;
import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.data.LegacyQuotaMapper;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Private SQLite history. One ordered worker; account changes use the existing Vault lock. Stores
 * an opaque local owner key, never tokens or plaintext remote account identifiers.
 */
final class QuotaHistoryStore {

    static final String DB = "quota-history.db", ACCOUNT = "history_account_key";
    static final int DAYS = 90, MAX_ROWS = 200000;

    private static final Object DATABASE = new Object();

    private static final ExecutorService WORKER =
            Executors.newSingleThreadExecutor(
                    r -> {
                        Thread t = new Thread(r, "quota-history");
                        t.setPriority(Thread.NORM_PRIORITY - 1);
                        return t;
                    });

    static void execute(Runnable r) {
        WORKER.execute(r);
    }

    static String currentAccount(Context c) {
        synchronized (Vault.class) {
            return account(c);
        }
    }

    private static String account(Context c) {
        String key = Store.p(c).getString(ACCOUNT, "");
        if (key.isEmpty()) {
            key = UUID.randomUUID().toString();
            Store.p(c).edit().putString(ACCOUNT, key).apply();
        }
        return key;
    }

    static void record(
            Context c,
            List<QuotaSnapshot.Period> incoming,
            long attempted,
            boolean failed,
            boolean both) {
        Context app = c.getApplicationContext();
        final String key;
        final long generation;
        synchronized (Vault.class) {
            key = account(app);
            generation = QueryState.generation(app);
        }
        List<QuotaHistory.Sample> samples = new ArrayList<>();
        for (int slot = 1; slot <= 2; slot++) {
            String id = LegacyQuotaMapper.id(slot);
            QuotaSnapshot.Period found = null;
            if (!failed && incoming != null)
                for (QuotaSnapshot.Period p : incoming)
                    if (p.id.equals(id) && p.observedAtMillis.isPresent()) found = p;
            if (found != null) samples.add(QuotaHistory.Sample.of(found));
            else if (both)
                samples.add(
                        new QuotaHistory.Sample(
                                id, attempted, 0, 0, Double.NaN, QuotaSnapshot.Source.UNKNOWN));
        }
        if (samples.isEmpty()) return;
        execute(
                () -> {
                    synchronized (DATABASE) {
                        if (!current(app, key, generation)) return;
                        try (Helper helper = new Helper(app)) {
                            SQLiteDatabase db = helper.getWritableDatabase();
                            db.beginTransaction();
                            try {
                                for (QuotaHistory.Sample sample : samples) {
                                    ContentValues values = new ContentValues();
                                    values.put("account_key", key);
                                    values.put("period", sample.periodId);
                                    values.put("at", sample.at);
                                    values.put("reset_at", sample.reset);
                                    values.put("duration", sample.duration);
                                    if (sample.known()) values.put("remaining", sample.remaining);
                                    else values.putNull("remaining");
                                    values.put("source", sample.source.name());
                                    db.insertOrThrow("observations", null, values);
                                }
                                prune(db, key, System.currentTimeMillis());
                                if (current(app, key, generation)) db.setTransactionSuccessful();
                            } finally {
                                db.endTransaction();
                            }
                            storageStatus(app, key, generation, false);
                        } catch (RuntimeException failure) {
                            Diagnostics.failure("history-write", failure);
                            storageStatus(app, key, generation, true);
                        }
                    }
                });
    }

    private static boolean current(Context c, String key, long generation) {
        synchronized (Vault.class) {
            return key.equals(Store.p(c).getString(ACCOUNT, ""))
                    && generation == QueryState.generation(c);
        }
    }

    private static void storageStatus(Context c, String key, long generation, boolean failed) {
        synchronized (Vault.class) {
            if (current(c, key, generation))
                Store.p(c).edit().putBoolean("history_storage_error", failed).apply();
        }
    }

    /** Mark an owner transition. History is partitioned and remains on disk. */
    static void accountChanged(Context c) {
        synchronized (Vault.class) {
            QueryState.generation(c);
        }
    }

    static List<QuotaHistory.Sample> load(Context c, long from) {
        String key = currentAccount(c);
        synchronized (DATABASE) {
            List<QuotaHistory.Sample> result = new ArrayList<>();
            try (Helper h = new Helper(c)) {
                SQLiteDatabase db = h.getWritableDatabase();
                prune(db, key, System.currentTimeMillis());
                // Include the preceding observation per period, for boundary/reset checks.
                String sql =
                        "SELECT period,at,reset_at,duration,remaining,source,rowid FROM"
                            + " observations WHERE account_key=? AND at>=? UNION ALL SELECT"
                            + " period,at,reset_at,duration,remaining,source,rowid FROM"
                            + " observations WHERE account_key=? AND rowid IN ((SELECT rowid FROM"
                            + " observations WHERE account_key=? AND period=? AND at<? ORDER BY at"
                            + " DESC LIMIT 1), (SELECT rowid FROM observations WHERE account_key=?"
                            + " AND period=? AND at<? ORDER BY at DESC LIMIT 1)) ORDER BY at,rowid";
                try (Cursor r =
                        db.rawQuery(
                                sql,
                                new String[] {
                                    key,
                                    "" + from,
                                    key,
                                    key,
                                    LegacyQuotaMapper.id(1),
                                    "" + from,
                                    key,
                                    LegacyQuotaMapper.id(2),
                                    "" + from
                                })) {
                    while (r.moveToNext())
                        result.add(
                                new QuotaHistory.Sample(
                                        r.getString(0),
                                        r.getLong(1),
                                        r.getLong(2),
                                        r.getLong(3),
                                        r.isNull(4) ? Double.NaN : r.getDouble(4),
                                        QuotaSnapshot.Source.valueOf(r.getString(5))));
                }
            }
            return result;
        }
    }

    static boolean clear(Context c) {
        final String owner;
        final long generation;
        synchronized (Vault.class) {
            owner = account(c);
            generation = QueryState.generation(c);
        }
        return clearForOwner(c, owner, generation);
    }

    static boolean clearForOwner(Context c, String owner, long generation) {
        boolean deleted = false;
        synchronized (DATABASE) {
            if (!current(c, owner, generation)) return false;
            try (Helper helper = new Helper(c)) {
                helper.getWritableDatabase()
                        .delete("observations", "account_key=?", new String[] {owner});
                deleted = true;
            } catch (RuntimeException failure) {
                Diagnostics.failure("history-clear", failure);
            }
        }
        synchronized (Vault.class) {
            if (!current(c, owner, generation)) return false;
            if (deleted) MonitorRuntime.reset(c);
            Store.p(c).edit().putBoolean("history_storage_error", !deleted).apply();
        }
        return deleted;
    }

    static final class Stats {

        final long records, historyBytes, cacheBytes, appBytes;

        Stats(long r, long h, long cache, long app) {
            records = r;
            historyBytes = h;
            cacheBytes = cache;
            appBytes = app;
        }
    }

    static Stats stats(Context c) {
        long count;
        String key = currentAccount(c);
        synchronized (DATABASE) {
            try (Helper h = new Helper(c)) {
                SQLiteDatabase db = h.getWritableDatabase();
                prune(db, key, System.currentTimeMillis());
                try (Cursor r =
                        db.rawQuery(
                                "SELECT COUNT(*) FROM observations WHERE account_key=?",
                                new String[] {key})) {
                    r.moveToFirst();
                    count = r.getLong(0);
                }
            }
        }
        File path = c.getDatabasePath(DB);
        long history =
                size(path)
                        + size(new File(path + "-wal"))
                        + size(new File(path + "-shm"))
                        + size(new File(path + "-journal"));
        long cache = size(c.getCacheDir()) + size(c.getCodeCacheDir());
        ApplicationInfo info = c.getApplicationInfo();
        long total = size(new File(info.dataDir)) + size(new File(info.sourceDir));
        if (info.splitSourceDirs != null)
            for (String split : info.splitSourceDirs) total += size(new File(split));
        return new Stats(count, history, cache, total);
    }

    static boolean clearCache(Context c) {
        return clearChildren(c.getCacheDir()) & clearChildren(c.getCodeCacheDir());
    }

    private static boolean clearChildren(File root) {
        File[] list = root.listFiles();
        if (list == null) return !root.exists() || root.isDirectory();
        boolean ok = true;
        for (File f : list) ok &= delete(f);
        return ok;
    }

    private static boolean delete(File f) {
        try {
            // Do not follow links outside the private cache.
            if (f.isDirectory() && !Files.isSymbolicLink(f.toPath())) {
                if (!clearChildren(f)) return false;
            }
            return !f.exists() || f.delete();
        } catch (SecurityException e) {
            return false;
        }
    }

    private static long size(File f) {
        try {
            if (!!Files.isSymbolicLink(f.toPath())) return 0;
            if (!f.isDirectory()) return f.length();
            long n = 0;
            File[] list = f.listFiles();
            if (list != null) for (File child : list) n += size(child);
            return n;
        } catch (SecurityException e) {
            return 0;
        }
    }

    private static void prune(SQLiteDatabase db, String key, long now) {
        db.delete(
                "observations",
                "account_key=? AND at<?",
                new String[] {key, "" + (now - DAYS * 86400000L)});
        long excess;
        try (Cursor count =
                db.rawQuery(
                        "SELECT COUNT(*) FROM observations WHERE account_key=?",
                        new String[] {key})) {
            count.moveToFirst();
            excess = count.getLong(0) - MAX_ROWS;
        }
        if (excess > 0)
            db.execSQL(
                    "DELETE FROM observations WHERE rowid IN (SELECT rowid FROM observations WHERE"
                            + " account_key=? ORDER BY at,rowid LIMIT ?)",
                    new Object[] {key, excess});
    }

    private static final class Helper extends SQLiteOpenHelper {

        Helper(Context c) {
            super(c, DB, null, 2);
        }

        public void onCreate(SQLiteDatabase db) {
            createV2(db);
        }

        private static void createV2(SQLiteDatabase db) {
            db.execSQL(
                    "CREATE TABLE observations (account_key TEXT NOT NULL, period TEXT NOT NULL, at"
                        + " INTEGER NOT NULL, reset_at INTEGER NOT NULL, duration INTEGER NOT NULL,"
                        + " remaining REAL, source TEXT NOT NULL, UNIQUE(account_key,period,at) ON"
                        + " CONFLICT REPLACE)");
            db.execSQL("CREATE INDEX history_owner_time ON observations(account_key,at)");
        }

        public void onUpgrade(SQLiteDatabase db, int old, int next) {
            if (old != 1 || next != 2)
                throw new IllegalStateException("Unsupported history schema");
            // SQLiteOpenHelper runs onUpgrade in a transaction. Never assign a missing legacy
            // owner to the current user: preserve such rows in an inaccessible orphan partition.
            db.execSQL("ALTER TABLE observations RENAME TO observations_v1");
            createV2(db);
            db.execSQL(
                    "INSERT INTO"
                        + " observations(account_key,period,at,reset_at,duration,remaining,source)"
                        + " SELECT COALESCE((SELECT NULLIF(MIN(account_key),'') FROM metadata"
                        + " HAVING COUNT(*)=1),'legacy:unknown'),"
                        + " period,at,reset_at,duration,remaining,source FROM observations_v1");
            db.execSQL("DROP TABLE observations_v1");
            db.execSQL("DROP TABLE metadata");
        }
    }
}
