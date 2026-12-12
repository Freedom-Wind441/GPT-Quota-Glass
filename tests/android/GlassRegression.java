package com.shwan.quotaglass;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;

/** Disposable AOSP test device only. Fixtures never enter production APK. */
public final class GlassRegression extends UiRegression {
    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            Context context = getTargetContext();
            check(
                    "V0.38.7".equals(Store.p(context).getString("glass_upgrade_fixture", "")),
                    "previous-version fixture survived upgrade");
            check(
                    Store.p(context).getInt("theme_seed", 0) == 0xff2678d6
                            && Store.p(context).getInt("interval", 0) == 15,
                    "theme and polling settings survived upgrade");
            a =
                    (MainActivity)
                            startActivitySync(
                                    new Intent(context, MainActivity.class)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            settle();
            check(!a.wizard && a.navigationDock != null, "upgraded app opens normally");
            check(
                    a.contentHost.ready
                            && a.contentHost.base.hasDisplayList()
                            && a.contentHost.scene.hasDisplayList(),
                    "ordinary and composed live nodes are recorded");
            check(rings(a.page) == 2, "home keeps both quota rings");
            shot("v0388-quota-light");
            for (int i = 0; i < 4; i++) {
                final int target = i;
                ui(() -> a.switchTab(target));
                check(a.tab == i, "navigation target " + i);
            }
            runOnMainSync(
                    () -> {
                        a.switchTab(1);
                        a.switchTab(3);
                        a.switchTab(2);
                    });
            settle();
            SystemClock.sleep(450);
            check(a.tab == 2, "rapid interrupted switching retains final target");
            ui(() -> a.openSection(9));
            LiquidSlider s = slider(a.page);
            check(s != null, "new material slider exists");
            for (int progress : new int[] {0, 50, 100}) {
                final int n = progress;
                ui(() -> s.setProgress(n));
                check(s.getProgress() == n, "exact slider endpoint/value " + n);
                shot("v0388-slider-" + n);
            }
            int[] pos = xy(s);
            long time = SystemClock.uptimeMillis();
            event(time, 0, pos[0] + s.getPaddingLeft(), pos[1] + s.getHeight() / 2f);
            event(
                    time,
                    2,
                    pos[0] + s.getWidth() - s.getPaddingRight(),
                    pos[1] + s.getHeight() / 2f);
            SystemClock.sleep(180);
            shot("v0388-slider-drag");
            event(
                    time,
                    1,
                    pos[0] + s.getWidth() - s.getPaddingRight(),
                    pos[1] + s.getHeight() / 2f);
            settle();
            ui(
                    () -> {
                        a.section = -1;
                        a.tab = 0;
                        a.render();
                    });
            for (int mode : new int[] {1, 2}) {
                final int m = mode;
                ui(
                        () -> {
                            Store.p(a).edit().putInt("theme_mode", m).apply();
                            a.render();
                        });
                shot(m == 1 ? "v0388-light" : "v0388-dark");
            }
            ui(
                    () -> {
                        Store.p(a).edit().putInt("theme_mode", 1).apply();
                        a.tab = 3;
                        a.section = -1;
                        a.render();
                    });
            int[] dock = xy(a.navigationDock);
            int px = dock[0] + a.navigationDock.getWidth() / 2,
                    py = dock[1] + a.navigationDock.getHeight() / 2;
            // Actual page source, not a fixed bitmap. Source changes must reach the dock
            // immediately.
            ui(
                    () -> {
                        a.page.setBackgroundColor(Color.RED);
                        a.currentScroll.setBackgroundColor(Color.RED);
                    });
            Bitmap red = capture();
            int rp = red.getPixel(px, py);
            red.recycle();
            ui(
                    () -> {
                        a.page.setBackgroundColor(Color.BLUE);
                        a.currentScroll.setBackgroundColor(Color.BLUE);
                    });
            Bitmap blue = capture();
            int bp = blue.getPixel(px, py);
            blue.recycle();
            check(
                    Math.abs(Color.red(rp) - Color.red(bp))
                                    + Math.abs(Color.blue(rp) - Color.blue(bp))
                            > 25,
                    "Dock pixels follow the real changed page source");
            ui(() -> a.render());
            ui(() -> a.currentScroll.scrollTo(0, 150));
            shot("v0388-dock-scroll");
            ui(() -> a.openSection(1));
            ui(() -> a.colorDialog());
            check(a.colorPanel != null && a.colorPanel.isShowing(), "existing colour dialog opens");
            check(
                    slider(a.colorPanel.getWindow().getDecorView()) != null,
                    "dialog retains brightness slider");
            shot("v0388-colour-dialog");
            ui(() -> a.colorPanel.dismiss());
            check(!GlassMaterial.capturing, "capture guard restored after drawing");
            result.putString(
                    "stream",
                    checks.toString() + "PASS " + count + " native glass regression assertions\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            try {
                shot("v0388-native-failure");
            } catch (Exception ignored) {
            }
            result.putString(
                    "stream",
                    checks.toString() + "FAIL " + android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
