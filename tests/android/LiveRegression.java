package com.shwan.quotaglass;

import android.app.*;
import android.content.*;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.service.notification.StatusBarNotification;

/** Destructive test fixture: ONLY disposable emulator/test device, no real account. Not shipped in app. */
public class LiveRegression extends Instrumentation {
    int checks;

    void check(boolean ok, String text) {
        if (!ok)
            throw new AssertionError(text);
        checks++;
    }

    @Override
    public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }

    @Override
    public void onStart() {
        Bundle out = new Bundle();
        try {
            if (Build.VERSION.SDK_INT < 36)
                throw new AssertionError("Requires API36+ test environment");
            Context c = getTargetContext();
            SharedPreferences p = Store.p(c);
            p.edit()
                    .clear()
                    .putInt("scope", 1)
                    .putInt("scope_second", 2)
                    .putBoolean("flash", true)
                    .putBoolean("onboarding_v20", true)
                    .apply();
            long now = System.currentTimeMillis();
            for (int mode : new int[] {0, 1, 2})
                for (int style : new int[] {0, 1})
                    for (int val : new int[] {0, 9, 65, 100}) {
                        p.edit()
                                .putInt("live_mode", mode)
                                .putInt(LiveContent.STYLE_KEY, style)
                                .putFloat("v1", val)
                                .putFloat("v2", 100 - val)
                                .putLong("t1", now)
                                .putLong("t2", now)
                                .putLong("r1", now + 18000000)
                                .putLong("r2", now + 604800000)
                                .apply();
                        Notification n =
                                LiveCapsule.build(c, SystemClock.elapsedRealtime() + 8000, false);
                        check(n.hasPromotableCharacteristics(), "Native promoted format");
                        check(
                                n.contentView == null && n.bigContentView == null,
                                "No custom RemoteViews");
                        check(n.getLargeIcon() == null, "No duplicate icon");
                        check(
                                n.extras.getString(Notification.EXTRA_TITLE).contains("%"),
                                "Native title retains values");
                        android.widget.RemoteViews rv =
                                Notification.Builder.recoverBuilder(c, n).createBigContentView();
                        check(rv != null, "Native system template created");
                    }
            p.edit().remove("v1").remove("v2").apply();
            Notification unknown =
                    LiveCapsule.build(c, SystemClock.elapsedRealtime() + 8000, false);
            check(
                    unknown.extras.getString(Notification.EXTRA_TITLE).contains("—"),
                    "Unknown not fabricated");
            Drawable icon = c.getDrawable(R.drawable.ic_live_quota);
            icon.setBounds(0, 0, 96, 96);
            Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
            icon.draw(new Canvas(b));
            int left = 96, right = -1, top = 96, bottom = -1;
            for (int y = 0; y < 96; y++)
                for (int x = 0; x < 96; x++)
                    if (Color.alpha(b.getPixel(x, y)) > 0) {
                        left = Math.min(left, x);
                        right = Math.max(right, x);
                        top = Math.min(top, y);
                        bottom = Math.max(bottom, y);
                    }
            check(
                    Math.abs(left - (95 - right)) <= 1 && Math.abs(top - (95 - bottom)) <= 1,
                    "Symmetric icon resource bounds");
            b.recycle();
            out.putString(
                    "stream",
                    "PASS native builder/template/resource checks: "
                            + checks
                            + ". No claim about ColorOS rendering or promotion.\n");
            finish(Activity.RESULT_OK, out);
        } catch (Throwable e) {
            out.putString("stream", e.toString());
            finish(Activity.RESULT_CANCELED, out);
        }
    }
}
