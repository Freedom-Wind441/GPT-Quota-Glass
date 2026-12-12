package com.shwan.quotaglass;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class Actions extends BroadcastReceiver {

    @Override
    public void onReceive(Context c, Intent i) {
        String action = i.getAction();
        if (GeminiRefresh.COMPLETED.equals(action)) GeminiRefresh.completion(c, i);
        if ("stop".equals(action)) Store.p(c).edit().putBoolean("notify", false).apply();
        Surfaces.refresh(c);
        if (GeminiRefresh.CHANGED.equals(action)) {
            Surfaces.attempt(
                    "Gemini alerts",
                    () -> GeminiSurfaces.committed(c, i.getBooleanExtra("manual", false)));
            GeminiRefresh.plan(c);
        }
    }
}
