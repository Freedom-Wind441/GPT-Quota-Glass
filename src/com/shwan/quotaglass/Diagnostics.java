package com.shwan.quotaglass;

import android.util.Log;

/** Deliberately excludes exception messages, URLs and payloads. */
final class Diagnostics {

    static void failure(String operation, Throwable failure) {
        Log.w("QuotaGlass", operation + ": " + failure.getClass().getSimpleName());
    }

    private Diagnostics() {}
}
