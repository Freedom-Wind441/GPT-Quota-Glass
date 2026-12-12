package com.shwan.quotaglass;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Separate Claude store. Scope is an opaque salted session/organization fingerprint. */
final class ClaudeHistoryStore {

    static final String DB = "claude-history.db";

    static final long RETENTION = 90L * 86400000L;

    static final class Sample {

        final int window;

        final long at, reset;

        final double used;

        Sample(int window, long at, long reset, double used) {
            this.window = window;
            this.at = at;
            this.reset = reset;
            this.used = used;
        }
    }

    private static void validate(String scope) {
        if (scope == null || !scope.matches("[0-9a-f]{64}"))
            throw new IllegalArgumentException("invalid scope");
    }

    private static boolean known(double n) {
        return Double.isFinite(n) && n >= 0 && n <= 100;
    }

    static void record(
            Context c,
            String scope,
            long at,
            double five,
            long fiveReset,
            double week,
            long weekReset) {
        recordIf(c, scope, at, five, fiveReset, week, weekReset, () -> true);
    }

    static boolean recordIf(
            Context c,
            String scope,
            long at,
            double five,
            long fiveReset,
            double week,
            long weekReset,
            BooleanSupplier allowed) {
        validate(scope);
        if (at <= 0 || fiveReset < 0 || weekReset < 0)
            throw new IllegalArgumentException("invalid time");
        if (!known(five) && !known(week)) return false;
        try (Helper h = new Helper(c)) {
            SQLiteDatabase db = h.getWritableDatabase();
            db.beginTransaction();
            try {
                if (!allowed.getAsBoolean()) return false;
                if (known(five)) insert(db, scope, 1, at, fiveReset, five);
                if (known(week)) insert(db, scope, 2, at, weekReset, week);
                db.delete(
                        "observations",
                        "scope=? AND at<?",
                        new String[] {
                            scope, Long.toString(System.currentTimeMillis() - RETENTION)
                        });
                db.execSQL(
                        "DELETE FROM observations WHERE rowid IN (SELECT rowid FROM observations"
                            + " WHERE scope=? ORDER BY at DESC,rowid DESC LIMIT -1 OFFSET 200000)",
                        new Object[] {scope});
                if (!allowed.getAsBoolean()) return false;
                db.setTransactionSuccessful();
                return true;
            } finally {
                db.endTransaction();
            }
        }
    }

    private static void insert(
            SQLiteDatabase db, String scope, int window, long at, long reset, double used) {
        ContentValues v = new ContentValues();
        v.put("scope", scope);
        v.put("window", window);
        v.put("at", at);
        v.put("reset_at", reset);
        v.put("used", used);
        db.insertOrThrow("observations", null, v);
    }

    static List<Sample> load(Context c, String scope, int limit) {
        validate(scope);
        limit = Math.max(1, Math.min(1000, limit));
        ArrayList<Sample> out = new ArrayList<>();
        try (Helper h = new Helper(c)) {
            SQLiteDatabase db = h.getWritableDatabase();
            try (Cursor r =
                    db.rawQuery(
                            "SELECT window,at,reset_at,used FROM observations WHERE scope=? ORDER"
                                    + " BY at DESC,rowid DESC LIMIT "
                                    + limit,
                            new String[] {scope})) {
                while (r.moveToNext())
                    out.add(
                            new Sample(
                                    (int) r.getLong(0),
                                    r.getLong(1),
                                    r.getLong(2),
                                    r.getDouble(3)));
            }
        }
        return out;
    }

    static void clearScope(Context c, String scope) {
        clearScopeIf(c, scope, () -> true);
    }

    static boolean clearScopeIf(Context c, String scope, BooleanSupplier allowed) {
        validate(scope);
        try (Helper h = new Helper(c)) {
            SQLiteDatabase db = h.getWritableDatabase();
            db.beginTransaction();
            try {
                if (!allowed.getAsBoolean()) return false;
                db.delete("observations", "scope=?", new String[] {scope});
                if (!allowed.getAsBoolean()) return false;
                db.setTransactionSuccessful();
                return true;
            } finally {
                db.endTransaction();
            }
        }
    }

    private static final class Helper extends SQLiteOpenHelper {

        Helper(Context c) {
            super(c, DB, null, 1);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL(
                    "CREATE TABLE observations (scope TEXT NOT NULL,window INTEGER NOT NULL,at"
                            + " INTEGER NOT NULL,reset_at INTEGER NOT NULL,used REAL NOT"
                            + " NULL,UNIQUE(scope,window,at) ON CONFLICT REPLACE)");
            db.execSQL("CREATE INDEX claude_scope_time ON observations(scope,at)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int old, int next) {
            throw new IllegalStateException("unsupported schema");
        }
    }

    private ClaudeHistoryStore() {}
}
