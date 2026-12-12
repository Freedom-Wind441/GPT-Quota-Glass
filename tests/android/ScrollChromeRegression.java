package com.shwan.quotaglass;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.*;
import android.widget.TextView;

/** Disposable device suite. Compilation is NOT evidence of execution. */
public final class ScrollChromeRegression extends UiRegression {
    TextView back(View v) {
        if (v instanceof TextView && ((TextView) v).getText().toString().startsWith("‹ "))
            return (TextView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView t = back(g.getChildAt(i));
                if (t != null)
                    return t;
            }
        }
        return null;
    }

    void exercise(String name) throws Exception {
        ChromeScrollView scroll = (ChromeScrollView) a.currentScroll;
        check(scroll.content() == a.page, "content ownership " + name);
        check(scroll.getChildAt(0).getHeight() >= scroll.getHeight(), "fill viewport " + name);
        TextView button = back(scroll);
        int[] initial = button == null ? null : xy(button);
        int range = Math.max(0, scroll.getChildAt(0).getHeight() - scroll.getHeight());
        for (float position : new float[] {0, .2f, .5f, .8f, 1, .6f, .3f, 0}) {
            int y = Math.round(range * position);
            ui(() -> scroll.scrollTo(0, y));
            check(scroll.getScrollY() == y, "position " + name);
            if (button != null) {
                int[] now = xy(button);
                check(now[0] == initial[0] && now[1] == initial[1], "fixed back " + name);
                check(button.getAlpha() == 1 && button.isClickable(), "clear usable back " + name);
            }
            int stable = scroll.getScrollY();
            SystemClock.sleep(40);
            check(scroll.getScrollY() == stable, "stopped stable " + name);
        }
        if (range > 0) {
            int[] origin = xy(scroll);
            long time = SystemClock.uptimeMillis();
            float x = origin[0] + scroll.getWidth() * .6f;
            float bottom = origin[1] + scroll.getHeight() * .7f;
            event(time, 0, x, bottom);
            event(time, 2, x, bottom - 100);
            event(time, 2, x, bottom - 60);
            event(time, 1, x, bottom - 60);
            settle();
            ui(() -> scroll.fling(2000));
            SystemClock.sleep(180);
            ui(() -> scroll.fling(-2000));
            settle();
            ui(() -> scroll.scrollTo(0, 0));
            check(scroll.getScrollY() == 0, "restore after fling " + name);
        }
        shot("v0383-" + name);
    }

    @Override
    public void onStart() {
        try {
            Store.p(getTargetContext()).edit().putBoolean("onboarding_v20", true).apply();
            a =
                    (MainActivity)
                            startActivitySync(
                                    new Intent(getTargetContext(), MainActivity.class)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            settle();
            for (int tab = 0; tab < 4; tab++) {
                final int target = tab;
                ui(() -> a.switchTab(target));
                exercise("main-" + tab);
            }
            for (int section = 0; section <= 10; section++) {
                final int target = section;
                ui(
                        () -> {
                            a.section = -1;
                            a.sectionHistory.clear();
                            a.render();
                            a.openSection(target);
                        });
                exercise("section-" + section);
            }
            ui(
                    () -> {
                        a.section = -1;
                        a.render();
                        a.colorDialog();
                    });
            check(a.colorPanel != null, "color panel opens");
            shot("v0383-color");
            ui(() -> a.colorPanel.cancel());
            Bundle result = new Bundle();
            result.putString(
                    "stream", checks.toString() + "DEVICE PASS " + count + " assertions\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable e) {
            Bundle result = new Bundle();
            result.putString("stream", "DEVICE FAIL " + android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
