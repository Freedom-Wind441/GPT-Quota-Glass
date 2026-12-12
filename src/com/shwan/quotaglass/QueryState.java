package com.shwan.quotaglass;

import android.content.Context;

import com.shwan.quotaglass.repository.QuotaRepository;

/**
 * Process-local epochs. All methods run under Vault.class; opaque session never leaves this
 * adapter.
 */
final class QueryState {

    private static String session, owner;
    private static long generation, version;

    static long generation(Context c) {
        synchronized (Vault.class) {
            return generationLocked(c);
        }
    }

    private static long generationLocked(Context c) {
        String current = Store.p(c).getString(PreferenceKeys.SESSION, "");
        String nextOwner = current.isEmpty() ? "" : QuotaHistoryStore.currentAccount(c);
        if (session == null || !session.equals(current) || !nextOwner.equals(owner)) {
            session = current;
            owner = nextOwner;
            generation++;
            version++;
        }
        return generation;
    }

    static long version(Context c) {
        synchronized (Vault.class) {
            generationLocked(c);
            return version;
        }
    }

    static long changed(Context c) {
        synchronized (Vault.class) {
            generationLocked(c);
            return ++version;
        }
    }

    static boolean current(Context c, QuotaRepository.Receipt r) {
        synchronized (Vault.class) {
            return r != null && r.generation == generationLocked(c) && r.version == version;
        }
    }
}
