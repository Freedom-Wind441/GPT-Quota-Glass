package com.shwan.quotaglass;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;

/** V0.38.2 device suite. Disposable install only; compile is not execution. */
public final class InteractionRegression extends UiRegression {
    ColorChoice choice(View v, String name) {
        if (v instanceof ColorChoice && name.contentEquals(((ColorChoice) v).label.getText()))
            return (ColorChoice) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                ColorChoice x = choice(g.getChildAt(i), name);
                if (x != null)
                    return x;
            }
        }
        return null;
    }

    ColorWheel wheel(View v) {
        if (v instanceof ColorWheel)
            return (ColorWheel) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                ColorWheel x = wheel(g.getChildAt(i));
                if (x != null)
                    return x;
            }
        }
        return null;
    }

    @Override
    public void onStart() {
        try {
            Store.p(getTargetContext())
                    .edit()
                    .putBoolean("onboarding_v20", true)
                    .putInt("language", 0)
                    .putInt("theme_seed", 0xff2678d6)
                    .putBoolean("low_latched_1", true)
                    .apply();
            a =
                    (MainActivity)
                            startActivitySync(
                                    new Intent(getTargetContext(), MainActivity.class)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            settle();
            for (int tab = 1; tab <= 3; tab++) {
                final int index = tab;
                ui(() -> a.switchTab(index));
                check(a.section == -1 && a.tab == tab, "destination " + tab);
                shot("v0382-tab-" + tab);
            }
            ui(() -> a.switchTab(1));
            ui(() -> a.openSection(1));
            check(choice(a.page, "紫色") != null, "visual palette");
            check(text(a.page, "应用主题") == null && text(a.page, "取消修改") == null, "no second apply");
            shot("v0382-theme");
            final android.widget.ScrollView before = a.currentScroll;
            ui(() -> choice(a.page, "紫色").performClick());
            check(a.currentScroll == before, "preset keeps page object");
            check(Store.p(a).getInt("theme_seed", 0) == 0xff8758d1, "one tap saves");
            check(choice(a.page, "紫色").isSelected(), "accessible selection");
            ui(() -> choice(a.page, "自定义颜色").performClick());
            AlertDialog panel = a.colorPanel;
            check(
                    panel != null && panel.getButton(-1).getText().toString().equals("完成"),
                    "done in panel");
            final ColorWheel w = wheel(panel.getWindow().getDecorView());
            ui(
                    () -> {
                        w.value = .3f;
                        w.changed.run();
                    });
            check(
                    a.colors.fill == w.color() && Store.p(a).getInt("theme_seed", 0) == 0xff8758d1,
                    "drag only updates palette");
            shot("v0382-color-panel");
            ui(() -> panel.getButton(-2).performClick());
            check(a.colorPanel == null && a.colors.fill == 0xff8758d1, "cancel restores");
            ui(() -> a.colorDialog());
            ui(
                    () -> {
                        a.colorSession.selected = 0xffdf634c;
                        a.colorPanel.getButton(-1).performClick();
                    });
            check(
                    Store.p(a).getInt("theme_seed", 0) == 0xffdf634c && a.colorPanel == null,
                    "done saves and closes");
            ui(() -> a.colorDialog());
            ui(
                    () -> {
                        ColorWheel ww = wheel(a.colorPanel.getWindow().getDecorView());
                        ww.value = .15f;
                        ww.changed.run();
                    });
            sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            settle();
            check(a.colors.fill == 0xffdf634c, "system back restores");
            ui(() -> a.colorDialog());
            ui(
                    () -> {
                        Store.p(a).edit().putInt("theme_seed", 0xff267a65).apply();
                        a.colorPanel.cancel();
                    });
            check(
                    Store.p(a).getInt("theme_seed", 0) == 0xff267a65 && a.colors.fill == 0xff267a65,
                    "cancel preserves later submission");
            ui(() -> a.navigateBack());
            check(a.section == -1 && a.tab == 1, "direct return");
            ui(() -> a.switchTab(2));
            check(text(a.page, "自动查询") != null && slider(a.page) != null, "inline reminders");
            check(Store.p(a).getBoolean("low_latched_1", false), "latch preserved");
            ui(
                    () -> {
                        a.switchTab(3);
                        a.switchTab(1);
                        a.openSection(1);
                    });
            check(!a.paging && a.currentScroll.getTranslationX() == 0, "rapid navigation settles");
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
