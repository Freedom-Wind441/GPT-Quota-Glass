package com.shwan.quotaglass;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;

/** Disposable emulator only; never bundled in the production APK. No real tokens. */
public class UiRegression extends Instrumentation {
    volatile MainActivity a;
    Window captureWindow;
    int count;
    StringBuilder checks = new StringBuilder();

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);
        prepareEmulatedSystemUi();
        ((Application) getTargetContext().getApplicationContext())
                .registerActivityLifecycleCallbacks(
                        new Application.ActivityLifecycleCallbacks() {
                            public void onActivityResumed(Activity activity) {
                                if (activity instanceof MainActivity) {
                                    a = (MainActivity) activity;
                                    a.setShowWhenLocked(true);
                                    a.setTurnScreenOn(true);
                                    a.getWindow()
                                            .addFlags(
                                                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                                }
                            }

                            public void onActivityCreated(Activity a, Bundle b) {}

                            public void onActivityStarted(Activity a) {}

                            public void onActivityPaused(Activity a) {}

                            public void onActivityStopped(Activity a) {}

                            public void onActivitySaveInstanceState(Activity a, Bundle b) {}

                            public void onActivityDestroyed(Activity a) {}
                        });
        start();
    }

    Bitmap widgetRing(int seed) {
        android.graphics.drawable.Drawable d =
                a.getDrawable(R.drawable.widget_ring_progress).mutate();
        d.setTint(WidgetArt.progressColor(seed));
        d.setLevel(10000);
        d.setBounds(0, 0, 180, 180);
        Bitmap b = Bitmap.createBitmap(180, 180, Bitmap.Config.ARGB_8888);
        d.draw(new Canvas(b));
        return b;
    }

    void prepareEmulatedSystemUi() {
        // Test VM only: a software-emulated SystemUI ANR dialog must not intercept app gestures.
        try {
            android.os.ParcelFileDescriptor fd =
                    getUiAutomation()
                            .executeShellCommand("settings put global hide_error_dialogs 1");
            try (InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(fd)) {
                byte[] buffer = new byte[256];
                while (in.read(buffer) >= 0) {}
            }
            android.view.accessibility.AccessibilityNodeInfo root =
                    getUiAutomation().getRootInActiveWindow();
            if (root != null
                    && !root.findAccessibilityNodeInfosByText("System UI").isEmpty()
                    && !root.findAccessibilityNodeInfosByText("responding").isEmpty()) {
                for (android.view.accessibility.AccessibilityNodeInfo node :
                        root.findAccessibilityNodeInfosByText("Wait"))
                    node.performAction(
                            android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);
            }
        } catch (Exception e) {
            throw new AssertionError("Test VM SystemUI setup failed", e);
        }
    }

    void check(boolean ok, String m) {
        if (!ok) {
            Bundle status = new Bundle();
            status.putString("stream", "FAIL " + m + "\n");
            sendStatus(1, status);
            throw new AssertionError(m);
        }
        checks.append("PASS ").append(m).append('\n');
        count++;
        if (count % 20 == 0) {
            Bundle status = new Bundle();
            status.putString("stream", "PROGRESS " + count + ": " + m + "\n");
            sendStatus(0, status);
        }
    }

    void settle() {
        waitForIdleSync();
        for (int i = 0; i < 100; i++) {
            final boolean[] done = {false};
            runOnMainSync(
                    () ->
                            done[0] =
                                    a != null
                                            && !a.paging
                                            && a.page.getWidth() > 0
                                            && a.page.getHeight() > 0);
            if (done[0]) {
                SystemClock.sleep(120);
                return;
            }
            SystemClock.sleep(50);
        }
        throw new AssertionError("UI did not settle within 5 seconds");
    }

    void ui(Runnable r) {
        runOnMainSync(r);
        settle();
    }

    File evidenceDir() {
        File dir = new File(getTargetContext().getFilesDir(), "ui-proof");
        if (!dir.isDirectory() && !dir.mkdirs())
            throw new AssertionError("Cannot create private UI evidence folder");
        return dir;
    }

    Bitmap capture() throws Exception {
        Bitmap b = getUiAutomation().takeScreenshot();
        if (b != null)
            return b;
        final Window w = captureWindow != null ? captureWindow : a.getWindow();
        View decor = w.getDecorView();
        Bitmap target =
                Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
        java.util.concurrent.CountDownLatch ready = new java.util.concurrent.CountDownLatch(1);
        int[] result = {-1};
        runOnMainSync(
                () ->
                        PixelCopy.request(
                                w,
                                target,
                                status -> {
                                    result[0] = status;
                                    ready.countDown();
                                },
                                new Handler(Looper.getMainLooper())));
        if (!ready.await(30, java.util.concurrent.TimeUnit.SECONDS)
                || result[0] != PixelCopy.SUCCESS) {
            target.recycle();
            throw new AssertionError("Window capture failed, PixelCopy status=" + result[0]);
        }
        return target;
    }

    void shot(String name) throws Exception {
        Bitmap b = capture();
        try (FileOutputStream out = new FileOutputStream(new File(evidenceDir(), name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        b.recycle();
    }

    TextView text(View v, String label) {
        if (v instanceof TextView && label.contentEquals(((TextView) v).getText()))
            return (TextView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView t = text(g.getChildAt(i), label);
                if (t != null)
                    return t;
            }
        }
        return null;
    }

    int rings(View v) {
        int n = v instanceof QuotaRing ? 1 : 0;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) n += rings(g.getChildAt(i));
        }
        return n;
    }

    LiquidSlider slider(View v) {
        if (v instanceof LiquidSlider)
            return (LiquidSlider) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                LiquidSlider t = slider(g.getChildAt(i));
                if (t != null)
                    return t;
            }
        }
        return null;
    }

    int[] xy(View v) {
        int[] p = new int[2];
        runOnMainSync(() -> v.getLocationOnScreen(p));
        return p;
    }

    void event(long t, int action, float x, float y) {
        MotionEvent e = MotionEvent.obtain(t, SystemClock.uptimeMillis(), action, x, y, 0);
        getUiAutomation().injectInputEvent(e, true);
        e.recycle();
    }

    void swipe(float x0, float x1, float y) {
        long t = SystemClock.uptimeMillis();
        event(t, 0, x0, y);
        for (int n = 1; n <= 10; n++) {
            SystemClock.sleep(20);
            event(t, 2, x0 + (x1 - x0) * n / 10, y);
        }
        event(t, 1, x1, y);
        settle();
    }

    void assertVisibleTitle(TextView v) {
        check(
                v.getPaint().measureText(v.getText().toString())
                        <= v.getWidth()
                                - v.getCompoundPaddingLeft()
                                - v.getCompoundPaddingRight()
                                + 1,
                "Widget short title fits full width");
    }

    void assertVisibleText(TextView v) {
        check(
                v != null && v.getWidth() > 0 && v.getHeight() >= v.getLineHeight(),
                "Widget number fits full text line");
        check(
                v.getPaint().measureText(v.getText().toString())
                        <= v.getWidth()
                                - v.getCompoundPaddingLeft()
                                - v.getCompoundPaddingRight()
                                + 1,
                "Widget complete percentage fits width");
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            Context c = getTargetContext();
            if (Build.VERSION.SDK_INT >= 33)
                c.getSystemService(LocaleManager.class)
                        .setApplicationLocales(new LocaleList(java.util.Locale.SIMPLIFIED_CHINESE));
            Store.p(c)
                    .edit()
                    .clear()
                    .putInt("theme_seed", 0xff2678d6)
                    .putInt("widget_mode", 2)
                    .putFloat("v1", 42)
                    .putFloat("v2", 71)
                    .apply();
            ActivityMonitor monitor = addMonitor(MainActivity.class.getName(), null, false);
            c.startActivity(
                    new Intent(c, MainActivity.class)
                            .addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK
                                            | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            a = (MainActivity) waitForMonitorWithTimeout(monitor, 20000);
            check(a != null, "Main Activity starts");
            runOnMainSync(
                    () -> {
                        a.setShowWhenLocked(true);
                        a.setTurnScreenOn(true);
                        a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    });
            for (int i = 0; i < 100; i++) {
                final boolean[] ready = {false};
                runOnMainSync(() -> ready[0] = a.hasWindowFocus() && a.page.getWidth() > 0);
                if (ready[0])
                    break;
                SystemClock.sleep(100);
            }
            SystemClock.sleep(700);
            TextView login = text(a.page, "登录 ChatGPT"), support = text(a.page, "支持哪些额度？");
            check(
                    login != null && login.getGravity() == Gravity.CENTER,
                    "Wizard primary login label remains centered");
            check(
                    support != null
                            && support.getGravity() == (Gravity.START | Gravity.CENTER_VERTICAL),
                    "Wizard supporting link retains start alignment");
            check(
                    a.wizardNext.getGravity() == login.getGravity(),
                    "Wizard login and next actions share alignment");
            shot("wizard-unconnected");
            int[] title0 = xy(text(a.page, "连接你的额度"));
            check(
                    title0[0] == xy(text(a.page, "Work / Codex · 5H限额与本周限额"))[0],
                    "Wizard title and subtitle share left alignment");
            int[] dots0 = xy(a.wizardDots), next0 = xy(a.wizardNext);
            check(
                    next0[1] - (dots0[1] + a.wizardDots.getHeight()) >= a.dp(18),
                    "Wizard dots have >=18dp space before next");
            check(
                    a.wizardDots.getTextSize() < a.wizardNext.getTextSize(),
                    "Wizard dots are visually subordinate");
            ui(
                    () -> {
                        Store.p(a).edit().putString("session", "invalid:test-fixture").apply();
                        a.render();
                    });
            SystemClock.sleep(1500);
            check(
                    a.wizardQueriedSession != null && Store.p(a).contains("query_at"),
                    "Connected wizard requests quota once (invalid-token error path)");
            long queryAt = Store.p(a).getLong("query_at", 0);
            ui(() -> a.render());
            check(
                    queryAt == Store.p(a).getLong("query_at", 0),
                    "Re-render does not repeat wizard query");
            check(
                    rings(a.page) == 1 && a.wizardRing.scope == 2,
                    "Connected wizard has only one weekly quota ring");
            check(
                    "71%".contentEquals(a.wizardPercent.getText()),
                    "Weekly ring shows weekly remaining percentage");
            check(
                    text(a.page, "账户已连接") == null,
                    "Connected wizard uses ring instead of status text");
            shot("wizard-weekly");
            int w = c.getResources().getDisplayMetrics().widthPixels,
                    h = c.getResources().getDisplayMetrics().heightPixels;
            swipe(w * .75f, w * .2f, h * .32f);
            check(a.step == 1, "Wizard swipe advances");
            check(
                    xy(text(a.page, "多久更新一次"))[0] == title0[0],
                    "Wizard next title aligns with first title");
            check(xy(a.wizardNext)[1] == next0[1], "Wizard footer stays fixed between pages");
            shot("wizard-interval");
            long t = SystemClock.uptimeMillis();
            event(t, 0, w * .7f, h * .32f);
            event(t, 2, w * .5f, h * .32f);
            SystemClock.sleep(150);
            check(a.previewScroll != null, "Neighbor wizard page is present during drag");
            shot("wizard-drag");
            event(t, 3, w * .5f, h * .32f);
            SystemClock.sleep(500);
            check(a.step == 1 && a.previewScroll == null, "Canceled wizard drag rolls back");
            swipe(w * .2f, w * .75f, h * .32f);
            check(a.step == 0, "Wizard right swipe returns");
            runOnMainSync(() -> a.finishWizard());
            SystemClock.sleep(180);
            shot("wizard-dismiss-frame");
            SystemClock.sleep(700);
            check(
                    !a.wizard && !a.paging && a.screenRoot.getChildCount() == 1,
                    "Wizard dismissal reveals home and removes overlay");
            shot("home");
            check(rings(a.page) == 2, "Home keeps two quota rings");
            final GlassDock dock = a.navigationDock;
            swipe(w * .75f, w * .2f, h * .3f);
            check(a.tab == 1 && a.navigationDock == dock, "Main swipe keeps same Dock object");
            shot("display");
            ui(() -> a.openSection(5));
            check(a.section == 5 && a.parentSection() == -1, "Display opens child widget page");
            shot("widget-settings");
            ui(() -> a.openSection(1));
            check(a.section == 1 && a.parentSection() == 5, "Nested page records parent hierarchy");
            ui(() -> a.navigateBack());
            check(a.section == 5, "Back restores immediate parent");
            t = SystemClock.uptimeMillis();
            event(t, 0, w * .25f, h * .28f);
            event(t, 2, w * .6f, h * .28f);
            SystemClock.sleep(100);
            check(
                    a.previewScroll == null && a.currentScroll.getTranslationX() == 0,
                    "Configuration controls do not intercept slider gestures");
            shot("hierarchy-drag");
            event(t, 1, w * .75f, h * .28f);
            sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            SystemClock.sleep(700);
            check(a.section == -1 && a.tab == 1, "Interactive back returns to display root");
            ui(
                    () -> {
                        a.tab = 2;
                        a.transition = 16;
                        a.navigate();
                    });
            ui(() -> a.openSection(9));
            LiquidSlider slider = slider(a.page);
            check(slider != null, "Reminder uses capsule LiquidSlider");
            int[] pos = xy(slider);
            float yy = pos[1] + slider.getHeight() / 2f;
            swipe(pos[0] + slider.getWidth() * .2f, pos[0] + slider.getWidth() * .8f, yy);
            check(
                    a.prefs().getInt("low_threshold", 0) > 65
                            && Store.p(a).getInt("low_threshold", 20) > 65
                            && a.section == 9,
                    "Slider drag changes value without page navigation; progress="
                            + slider.getProgress()
                            + ", saved="
                            + Store.p(a).getInt("low_threshold", 0)
                            + ", section="
                            + a.section
                            + ", x="
                            + pos[0]
                            + ", y="
                            + pos[1]
                            + ", width="
                            + slider.getWidth());
            shot("slider-rest");
            t = SystemClock.uptimeMillis();
            event(t, 0, pos[0] + slider.getWidth() * .6f, yy);
            SystemClock.sleep(170);
            shot("slider-pressed");
            event(t, 1, pos[0] + slider.getWidth() * .6f, yy);
            SystemClock.sleep(500);
            ui(
                    () -> {
                        a.section = -1;
                        a.sectionHistory.clear();
                        a.tab = 0;
                        a.render();
                    });
            for (int mode = 0; mode < 3; mode++) {
                final int m = mode;
                ui(
                        () -> {
                            Store.p(a).edit().putInt("material", m).apply();
                            a.render();
                        });
                GlassDock d = a.navigationDock;
                int[] p = xy(d);
                int px = p[0] + d.getWidth() / 2, py = p[1] + d.getHeight() / 2;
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
                                > 30,
                        "Dock live source changes, material " + mode);
            }
            ui(
                    () -> {
                        Store.p(a).edit().putInt("material", 0).apply();
                        a.render();
                    });
            shot("dock-light");
            ui(
                    () -> {
                        Store.p(a).edit().putInt("theme_mode", 2).apply();
                        a.render();
                    });
            shot("dock-dark");
            ui(
                    () -> {
                        Store.p(a).edit().putInt("theme_mode", 1).apply();
                        a.render();
                    });
            ui(
                    () -> {
                        for (int[] size :
                                new int[][] {{160, 80}, {220, 110}, {340, 180}, {180, 260}}) {
                            RemoteViews rv = QuotaWidget.render(a, size[0], size[1]);
                            View widget = rv.apply(a, new FrameLayout(a));
                            int ww = a.dp(size[0]), hh = a.dp(size[1]);
                            widget.measure(
                                    View.MeasureSpec.makeMeasureSpec(ww, View.MeasureSpec.EXACTLY),
                                    View.MeasureSpec.makeMeasureSpec(hh, View.MeasureSpec.EXACTLY));
                            widget.layout(0, 0, ww, hh);
                            assertVisibleText(
                                    (TextView)
                                            widget.findViewById(
                                                    new WidgetLayoutPolicy(
                                                                            size[0], size[1], 1,
                                                                            true)
                                                                    .ring
                                                            ? R.id.widget_ring_value_0
                                                            : R.id.dual_value_0));
                            assertVisibleText(
                                    (TextView)
                                            widget.findViewById(
                                                    new WidgetLayoutPolicy(
                                                                            size[0], size[1], 1,
                                                                            true)
                                                                    .ring
                                                            ? R.id.widget_ring_value_1
                                                            : R.id.dual_value_1));
                            Bitmap b = Bitmap.createBitmap(ww, hh, Bitmap.Config.ARGB_8888);
                            widget.draw(new Canvas(b));
                            try (FileOutputStream out =
                                    new FileOutputStream(
                                            new File(
                                                    evidenceDir(),
                                                    "widget-" + size[0] + "x" + size[1]
                                                            + ".png"))) {
                                b.compress(Bitmap.CompressFormat.PNG, 100, out);
                            } catch (Exception e) {
                                throw new RuntimeException(e);
                            }
                            b.recycle();
                        }
                    });
            ui(
                    () -> {
                        Bitmap blue = widgetRing(new WidgetAppearance(a).seed);
                        int first =
                                blue.getPixel(
                                        blue.getWidth() / 2, Math.round(blue.getHeight() * .048f));
                        Store.p(a).edit().putInt("theme_seed", 0xffdf634c).apply();
                        Bitmap coral = widgetRing(new WidgetAppearance(a).seed);
                        int second =
                                coral.getPixel(
                                        coral.getWidth() / 2,
                                        Math.round(coral.getHeight() * .048f));
                        check(first != second, "Widget indicator pixels change with theme seed");
                        check(
                                Color.alpha(
                                                coral.getPixel(
                                                        coral.getWidth() / 2,
                                                        coral.getHeight() / 2))
                                        == 0,
                                "Widget ring center is transparent");
                        blue.recycle();
                        coral.recycle();
                        a.tab = 1;
                        a.section = -1;
                        a.render();
                    });
            shot("coral-display");
            ui(
                    () -> {
                        TextView title = text(a.page, "桌面组件预览");
                        LinearLayout preview = (LinearLayout) title.getParent();
                        FrameLayout stage = (FrameLayout) preview.getChildAt(1);
                        check(
                                stage.getChildCount() == 1
                                        && stage.findViewById(R.id.widget_root) != null,
                                "Preview uses actual RemoteViews layout");
                        check(
                                ((LinearLayout.LayoutParams) preview.getLayoutParams()).bottomMargin
                                        >= a.dp(20),
                                "Preview reserves bottom spacing before action");
                    });
            check(
                    a.getPackageManager()
                                    .getActivityInfo(new ComponentName(a, MainActivity.class), 0)
                                    .icon
                            == R.mipmap.ic_launcher,
                    "Main activity explicitly uses current adaptive icon");
            result.putString(
                    "stream",
                    checks.toString()
                            + "PASS native V0.36 checks="
                            + count
                            + "; fontScale="
                            + c.getResources().getConfiguration().fontScale
                            + "\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable e) {
            try {
                shot("native-failure");
            } catch (Exception ignored) {
            }
            result.putString("stream", checks.toString() + "FAIL " + e + "\n");
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
