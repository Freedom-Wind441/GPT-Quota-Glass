package com.shwan.quotaglass;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;

/** Actual Android English-layout test, including all five font selections. */
public final class UiEnglishRegression extends UiRegression {
    void englishTree(View v) {
        if (v.getVisibility() != View.VISIBLE)
            return;
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            String s = t.getText().toString();
            check(!s.matches("(?s).*[\\p{IsHan}].*"), "English text: " + s.replace('\n', ' '));
            if (t.getLayout() != null && t.getWidth() > 0 && s.length() > 0) {
                check(
                        t.getHeight()
                                >= t.getLayout().getHeight()
                                        + t.getCompoundPaddingTop()
                                        + t.getCompoundPaddingBottom(),
                        "English text height fits: "
                                + s.replace('\n', ' ')
                                + " actual="
                                + t.getHeight()
                                + " expected="
                                + (t.getLayout().getHeight()
                                        + t.getCompoundPaddingTop()
                                        + t.getCompoundPaddingBottom()));
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) englishTree(g.getChildAt(i));
        }
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            Context c = getTargetContext();
            if (Build.VERSION.SDK_INT >= 33)
                c.getSystemService(LocaleManager.class)
                        .setApplicationLocales(new LocaleList(java.util.Locale.ENGLISH));
            SystemClock.sleep(800);
            Store.p(c)
                    .edit()
                    .clear()
                    .putInt("language", 1)
                    .putInt("widget_mode", 2)
                    .putFloat("v1", 100)
                    .putFloat("v2", 59)
                    .putString("session", "invalid:english-test")
                    .apply();
            ActivityMonitor monitor = addMonitor(MainActivity.class.getName(), null, false);
            c.startActivity(
                    new Intent(c, MainActivity.class)
                            .addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK
                                            | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            a = (MainActivity) waitForMonitorWithTimeout(monitor, 20000);
            check(a != null, "English Activity starts");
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
            SystemClock.sleep(800);
            check(UiStrings.english(a), "English language applied");
            englishTree(a.page);
            englishTree(a.wizardFooter);
            shot("english-wizard-weekly");
            final int titleTop = xy(text(a.page, UiStrings.t(a, "连接你的额度")))[1];
            for (int step = 1; step <= 2; step++) {
                final int target = step;
                ui(
                        () -> {
                            a.step = target;
                            a.transition = 16;
                            a.navigate();
                        });
                englishTree(a.page);
                englishTree(a.wizardFooter);
                check(
                        xy(text(a.page, UiStrings.t(a, target == 1 ? "多久更新一次" : "放在你看得到的地方")))[1]
                                == titleTop,
                        "English wizard title baseline stays aligned, step " + target);
                shot("english-wizard-" + step);
            }
            ui(() -> a.finishWizard());
            check(!a.wizard, "English onboarding finishes");
            for (int font = 0; font < 5; font++) {
                final int choice = font;
                ui(
                        () -> {
                            Store.p(a).edit().putInt("font_mode", choice).apply();
                            a.tab = 3;
                            a.section = -1;
                            a.render();
                        });
                englishTree(a.page);
                shot("english-settings-font-" + font);
                ui(
                        () -> {
                            a.tab = 0;
                            a.transition = -16;
                            a.navigate();
                        });
                englishTree(a.page);
                englishTree(a.navigationDock);
                shot("english-home-font-" + font);
                ui(
                        () -> {
                            for (int[] size :
                                    new int[][] {
                                        {160, 80}, {220, 110}, {340, 180}, {220, 400}, {400, 220},
                                        {180, 260}, {160, 110}, {120, 160}
                                    }) {
                                RemoteViews rv = QuotaWidget.render(a, size[0], size[1]);
                                View widget = rv.apply(a, new FrameLayout(a));
                                int w = a.dp(size[0]), h = a.dp(size[1]);
                                widget.measure(
                                        View.MeasureSpec.makeMeasureSpec(
                                                w, View.MeasureSpec.EXACTLY),
                                        View.MeasureSpec.makeMeasureSpec(
                                                h, View.MeasureSpec.EXACTLY));
                                widget.layout(0, 0, w, h);
                                englishTree(widget);
                                if (new WidgetLayoutPolicy(
                                                size[0],
                                                size[1],
                                                a.getResources().getConfiguration().fontScale,
                                                true)
                                        .tiny) {
                                    assertVisibleTitle(
                                            (TextView) widget.findViewById(R.id.dual_title_0));
                                    assertVisibleTitle(
                                            (TextView) widget.findViewById(R.id.dual_title_1));
                                }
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
                                if (new WidgetLayoutPolicy(
                                                size[0],
                                                size[1],
                                                a.getResources().getConfiguration().fontScale,
                                                true)
                                        .ring) {
                                    for (int n = 0; n < 2; n++) {
                                        TextView label =
                                                (TextView)
                                                        widget.findViewById(
                                                                n == 0
                                                                        ? R.id.widget_ring_value_0
                                                                        : R.id.widget_ring_value_1);
                                        View circle =
                                                widget.findViewById(
                                                        n == 0
                                                                ? R.id.widget_ring_0
                                                                : R.id.widget_ring_1);
                                        check(
                                                label.getPaint()
                                                                .measureText(
                                                                        label.getText().toString())
                                                        <= Math.min(
                                                                        circle.getWidth(),
                                                                        circle.getHeight())
                                                                * .8f,
                                                "Percentage stays within ring interior, font "
                                                        + choice
                                                        + " size "
                                                        + size[0]
                                                        + "x"
                                                        + size[1]);
                                    }
                                }
                                Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                                widget.draw(new Canvas(b));
                                try (FileOutputStream out =
                                        new FileOutputStream(
                                                new File(
                                                        evidenceDir(),
                                                        "english-widget-font-"
                                                                + choice
                                                                + "-"
                                                                + size[0]
                                                                + ".png"))) {
                                    b.compress(Bitmap.CompressFormat.PNG, 100, out);
                                } catch (Exception e) {
                                    throw new RuntimeException(e);
                                }
                                b.recycle();
                            }
                        });
            }
            ui(
                    () -> {
                        Store.p(a).edit().putInt("font_mode", 4).apply();
                        a.tab = 1;
                        a.section = -1;
                        a.render();
                    });
            englishTree(a.page);
            shot("english-display");
            for (int section = 0; section <= 9; section++) {
                final int target = section;
                ui(
                        () -> {
                            a.section = target;
                            a.render();
                        });
                englishTree(a.page);
                shot("english-section-" + section);
            }
            AlertDialog[] d = {null};
            ui(
                    () ->
                            d[0] =
                                    UiStyle.show(
                                            a.dialogBuilder()
                                                    .setTitle("字体")
                                                    .setSingleChoiceItems(
                                                            UiStyle.FONT_NAMES,
                                                            4,
                                                            (dialog, n) -> {})
                                                    .setNegativeButton("取消", null)));
            englishTree(d[0].getWindow().getDecorView());
            captureWindow = d[0].getWindow();
            shot("english-font-picker");
            captureWindow = null;
            ui(() -> d[0].dismiss());
            ui(
                    () ->
                            d[0] =
                                    UiStyle.show(
                                            a.dialogBuilder()
                                                    .setTitle("查询间隔")
                                                    .setSingleChoiceItems(
                                                            ScheduleReceiver.LABELS,
                                                            2,
                                                            (dialog, n) -> {})
                                                    .setNegativeButton("取消", null)));
            englishTree(d[0].getWindow().getDecorView());
            captureWindow = d[0].getWindow();
            shot("english-interval-picker");
            captureWindow = null;
            ui(() -> d[0].dismiss());
            ActivityMonitor switched = addMonitor(MainActivity.class.getName(), null, false);
            runOnMainSync(() -> UiStrings.language(a, 0));
            MainActivity chinese = (MainActivity) waitForMonitorWithTimeout(switched, 20000);
            check(
                    chinese != null && !UiStrings.english(chinese),
                    "Language picker action recreates in Chinese");
            a = chinese;
            SystemClock.sleep(800);
            ActivityMonitor englishAgain = addMonitor(MainActivity.class.getName(), null, false);
            runOnMainSync(() -> UiStrings.language(a, 1));
            MainActivity englishActivity =
                    (MainActivity) waitForMonitorWithTimeout(englishAgain, 20000);
            check(
                    englishActivity != null && UiStrings.english(englishActivity),
                    "Language picker action recreates in English");
            a = englishActivity;
            SystemClock.sleep(800);
            ui(
                    () -> {
                        a.tab = 3;
                        a.section = -1;
                        a.sectionHistory.clear();
                        a.render();
                    });
            englishTree(a.page);
            shot("english-language-switch-settings");
            result.putString(
                    "stream",
                    checks.toString()
                            + "PASS English UI and five fonts; checks="
                            + count
                            + "; fontScale="
                            + c.getResources().getConfiguration().fontScale
                            + "\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable e) {
            try {
                shot("english-failure");
            } catch (Exception ignored) {
            }
            result.putString("stream", checks.toString() + "FAIL English " + e + "\n");
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
