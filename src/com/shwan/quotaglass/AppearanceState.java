package com.shwan.quotaglass;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.os.Build;

/** Window-scoped execution state. No service, preference listener or frame-based policy probe. */
final class AppearanceState {

    interface Owner {

        AppearanceState appearanceState();
    }

    private final SharedPreferences prefs;

    private final Runnable changed;

    private boolean lensFailed, samplingFailed;

    private int manual;

    int epoch;

    AppearancePolicy.Config config;

    AppearanceState(SharedPreferences prefs, Runnable changed) {
        this.prefs = prefs;
        this.changed = changed;
        refresh(false);
    }

    static AppearanceState from(Context context) {
        while (context != null) {
            if (context instanceof Owner) return ((Owner) context).appearanceState();
            if (!(context instanceof ContextWrapper)) break;
            Context next = ((ContextWrapper) context).getBaseContext();
            if (next == context) break;
            context = next;
        }
        return null;
    }

    boolean degraded() {
        return lensFailed || samplingFailed;
    }

    void refresh(boolean recover) {
        boolean automatic = AppearancePreferences.automatic(prefs);
        int next = AppearancePreferences.manual(prefs);
        if (config != null
                && automatic == config.automatic
                && next == manual
                && !(recover && (lensFailed || samplingFailed))) return;
        manual = next;
        lensFailed = samplingFailed = false;
        config = AppearancePolicy.resolve(automatic, manual, Build.VERSION.SDK_INT, false, false);
        epoch++;
    }

    void failed(int expectedEpoch, boolean sampling) {
        if (expectedEpoch != epoch || sampling && samplingFailed || !sampling && lensFailed) return;
        if (sampling) samplingFailed = true;
        else lensFailed = true;
        config =
                AppearancePolicy.resolve(
                        config.automatic,
                        manual,
                        Build.VERSION.SDK_INT,
                        lensFailed,
                        samplingFailed);
        epoch++;
        changed.run();
    }
}
