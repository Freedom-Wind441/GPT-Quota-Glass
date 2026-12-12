package com.shwan.quotaglass;

import android.app.*;
import android.content.*;
import android.os.*;

/** Runs on V0.38.7 first, in a disposable emulator; no account credentials. */
public final class GlassUpgradeFixture extends UiRegression {
    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            Store.p(getTargetContext())
                    .edit()
                    .clear()
                    .putBoolean("onboarding_v20", true)
                    .putString("glass_upgrade_fixture", "V0.38.7")
                    .putInt("theme_mode", 1)
                    .putInt("theme_seed", 0xff2678d6)
                    .putInt("font_mode", 1)
                    .putInt("interval", 15)
                    .apply();
            a =
                    (MainActivity)
                            startActivitySync(
                                    new Intent(getTargetContext(), MainActivity.class)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            settle();
            ui(
                    () -> {
                        Store.save(a, 1, 42, "手动记录");
                        Store.save(a, 2, 71, "手动记录");
                        a.render();
                    });
            shot("v0387-baseline");
            result.putString("stream", "PASS disposable baseline fixture written\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable e) {
            result.putString("stream", "FAIL " + android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
