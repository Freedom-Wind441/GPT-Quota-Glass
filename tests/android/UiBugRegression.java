package com.shwan.quotaglass;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;

/** Disposable emulator only. No fixture enters production classes. */
public final class UiBugRegression extends UiRegression {
    float dockPosition() throws Exception {
        java.lang.reflect.Field f = GlassDock.class.getDeclaredField("position");
        f.setAccessible(true);
        return f.getFloat(a.navigationDock);
    }

    LivePreview preview(View v) {
        if (v instanceof LivePreview)
            return (LivePreview) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                LivePreview x = preview(g.getChildAt(i));
                if (x != null)
                    return x;
            }
        }
        return null;
    }

    void frameWait() {
        waitForIdleSync();
        SystemClock.sleep(400);
        waitForIdleSync();
    }

    void loginGeometry() {
        TextView label = text(a.page, UiStrings.t(a, "登录 ChatGPT"));
        check(label != null, "login label exists");
        LinearLayout group = (LinearLayout) label.getParent();
        View icon = group.getChildAt(0);
        check(icon instanceof ImageView && label == group.getChildAt(1), "one icon-label group");
        check(
                Math.abs(
                                (icon.getTop() + icon.getBottom()) / 2f
                                        - (label.getTop() + label.getBottom()) / 2f)
                        <= a.dp(2),
                "vertical centers");
        check(
                Math.abs((icon.getLeft() + label.getRight()) / 2f - group.getWidth() / 2f)
                        <= a.dp(2),
                "group centered");
        check(label.getBottom() <= group.getHeight() - group.getPaddingBottom(), "label fits");
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            Store.p(getTargetContext()).edit().clear().putBoolean("onboarding_v20", false).apply();
            a =
                    (MainActivity)
                            startActivitySync(
                                    new Intent(getTargetContext(), MainActivity.class)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            settle();
            loginGeometry();
            shot("v0387-login");
            ui(
                    () -> {
                        a.step = 1;
                        a.transition = 16;
                        a.navigate();
                    });
            ui(() -> a.navigateBack());
            loginGeometry();
            ui(() -> a.finishWizard());
            ui(() -> a.switchTab(3));
            ui(() -> text(a.page, UiStrings.t(a, "使用引导")).performClick());
            loginGeometry();
            ui(() -> a.finishWizard());
            for (int i = 0; i < 4; i++) {
                final int n = i;
                ui(() -> a.switchTab(n));
                frameWait();
                check(a.tab == n && Math.abs(dockPosition() - n) < .001, "Dock endpoint " + n);
            }
            for (int i = 0; i < 20; i++) {
                final int n = i % 4;
                runOnMainSync(
                        () -> {
                            a.switchTab((n + 1) % 4);
                            a.switchTab((n + 2) % 4);
                            a.switchTab(n);
                        });
                settle();
                frameWait();
                check(a.tab == n && Math.abs(dockPosition() - n) < .001, "rapid endpoint " + n);
            }
            ui(() -> a.switchTab(1));
            ui(
                    () -> {
                        a.gestureDrag(-a.contentHost.getWidth() * .6f);
                        a.swipeRelease(-a.contentHost.getWidth() * .6f, 0, false);
                    });
            frameWait();
            check(a.tab == 2 && Math.abs(dockPosition() - 2) < .001, "swipe commits");
            ui(
                    () -> {
                        a.gestureDrag(-a.contentHost.getWidth() * .2f);
                        a.swipeRelease(0, 0, true);
                    });
            frameWait();
            check(a.tab == 2 && Math.abs(dockPosition() - 2) < .001, "canceled swipe settles");
            ui(() -> a.switchTab(3));
            ui(() -> a.currentScroll.scrollTo(0, 200));
            frameWait();
            check(Math.abs(dockPosition() - 3) < .001, "vertical scroll preserves selection");
            shot("v0387-dock-settings");
            ui(
                    () -> {
                        Store.save(a, 1, 16, "手动记录");
                        Store.save(a, 2, 53, "手动记录");
                        a.switchTab(1);
                    });
            ui(() -> a.openSection(7));
            LivePreview p = preview(a.page);
            check(p != null, "preview exists");
            final ScrollView scroller = a.currentScroll;
            View header = p.title;
            ui(() -> scroller.scrollTo(0, 100));
            int y = scroller.getScrollY();
            for (int i = 0; i < 12; i++) {
                final int mode = i % 3, style = i % 2;
                runOnMainSync(
                        () -> {
                            Store.p(a)
                                    .edit()
                                    .putInt("live_mode", mode)
                                    .putInt(LiveContent.STYLE_KEY, style)
                                    .apply();
                        });
                frameWait();
                check(
                        a.currentScroll == scroller && preview(a.page) == p && p.title == header,
                        "stable preview/page identity");
                check(p.template.getChildCount() == 1, "one rendered template");
                check(
                        p.chip.getText().toString().endsWith(new LiveContent(a, false).chip()),
                        "latest selection content");
                check(Math.abs(scroller.getScrollY() - y) <= a.dp(2), "scroll position retained");
            }
            shot("v0387-live-preview");
            result.putString(
                    "stream", checks.toString() + "PASS " + count + " Android UI assertions\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable e) {
            result.putString(
                    "stream",
                    checks.toString() + "FAIL " + android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
