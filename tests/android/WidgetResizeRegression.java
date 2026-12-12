package com.shwan.quotaglass;

import android.app.Instrumentation;
import android.os.Bundle;
import android.os.Parcel;
import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.RemoteViews;
import android.util.SizeF;

/** Run ONLY on a disposable Android test device. Compilation is not a test pass. */
public final class WidgetResizeRegression extends Instrumentation {
    private static void check(boolean ok, String reason) {
        if (!ok)
            throw new AssertionError(reason);
    }

    private static void size(Context c, View v, int w, int h) {
        float d = c.getResources().getDisplayMetrics().density;
        int x = Math.round(w * d), y = Math.round(h * d);
        v.measure(
                View.MeasureSpec.makeMeasureSpec(x, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(y, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, x, y);
    }

    private static void fit(TextView text) {
        check(text != null && text.getVisibility() == View.VISIBLE, "core text exists");
        check(
                text.getPaint().measureText(text.getText().toString()) <= text.getWidth() + 1,
                "complete text fits");
        android.graphics.Paint.FontMetrics fm = text.getPaint().getFontMetrics();
        check(fm.descent - fm.ascent <= text.getHeight() + 1, "font line fits measured height");
    }

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);
        start();
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            Context c = getTargetContext();
            Store.p(c).edit().putInt("scope", 1).putInt("scope_second", 2).apply();
            int count = 0;
            for (int font = 0; font < 5; font++)
                for (int mode : new int[] {0, 1, 2})
                    for (float quota : new float[] {0, 9, 65, 100}) {
                        Store.p(c)
                                .edit()
                                .putInt("widget_mode", mode)
                                .putInt("font_mode", font)
                                .putFloat("v1", quota)
                                .putFloat("v2", 100 - quota)
                                .putLong("r1", System.currentTimeMillis() + 8640000000L)
                                .putLong("t1", System.currentTimeMillis())
                                .putLong("t2", System.currentTimeMillis())
                                .remove("query_error")
                                .apply();
                        for (int[] s :
                                new int[][] {
                                    {120, 80}, {220, 80}, {120, 170}, {120, 320}, {220, 320},
                                    {220, 560}, {279, 180}, {280, 180}, {300, 180}, {480, 320}
                                }) {
                            RemoteViews frozen = QuotaWidget.render(c, s[0], s[1]);
                            runOnMainSync(
                                    () -> {
                                        View v = frozen.apply(c, new FrameLayout(c));
                                        size(c, v, s[0], s[1]);
                                        size(c, v, s[0], s[1]);
                                        int[] selection = Store.selection(c, "widget");
                                        for (int n = 0; n < selection.length; n++) {
                                            TextView number =
                                                    v.findViewById(
                                                            n == 0
                                                                    ? R.id.widget_ring_value_0
                                                                    : R.id.widget_ring_value_1);
                                            if (number == null)
                                                number =
                                                        v.findViewById(
                                                                n == 0
                                                                        ? R.id.dual_value_0
                                                                        : R.id.dual_value_1);
                                            fit(number);
                                            fit(
                                                    v.findViewById(
                                                            n == 0
                                                                    ? R.id.dual_title_0
                                                                    : R.id.dual_title_1));
                                            android.widget.ImageView progress =
                                                    v.findViewById(
                                                            n == 0
                                                                    ? R.id.widget_ring_0
                                                                    : R.id.widget_ring_1);
                                            if (progress != null) {
                                                check(
                                                        !(progress.getDrawable()
                                                                instanceof
                                                                android.graphics.drawable
                                                                        .BitmapDrawable),
                                                        "ring is native vector geometry");
                                                check(
                                                        progress.getDrawable().getLevel()
                                                                == Math.round(
                                                                        Math.max(
                                                                                        0,
                                                                                        Math.min(
                                                                                                100,
                                                                                                Store
                                                                                                        .p(
                                                                                                                c)
                                                                                                        .getFloat(
                                                                                                                "v"
                                                                                                                        + selection[
                                                                                                                                n],
                                                                                                                0)))
                                                                                * 100),
                                                        "native ring level matches remaining quota");
                                                check(
                                                        progress.getImageTintList()
                                                                        .getDefaultColor()
                                                                == WidgetArt.progressColor(
                                                                        Store.p(c)
                                                                                .getInt(
                                                                                        "theme_seed",
                                                                                        0xff007aff)),
                                                        "theme reaches active arc tint");
                                            }
                                            check(
                                                    number.getText()
                                                            .toString()
                                                            .equals(
                                                                    QuotaWidget.percent(
                                                                            c, selection[n])),
                                                    "selected remaining value and order");
                                            float before = number.getTextSize();
                                            size(c, v, s[0] * 2, s[1] * 2);
                                            size(c, v, s[0] * 2, s[1] * 2);
                                            fit(number);
                                            check(
                                                    number.getTextSize() >= before,
                                                    "frozen native text never shrinks when enlarged");
                                            size(c, v, s[0], s[1]);
                                            size(c, v, s[0], s[1]);
                                            check(
                                                    Math.abs(number.getTextSize() - before) < 2,
                                                    "shrink restores typography");
                                        }
                                    });
                            count++;
                        }
                    }
            for (float remaining : new float[] {100, 65, 9, 0}) {
                Store.p(c).edit().putFloat("v1", remaining).apply();
                android.graphics.Bitmap bar = WidgetArt.bar(c, 1, true, 0xff2678d6);
                int colored = 0, first = 96, last = -1;
                int active = WidgetArt.progressColor(0xff2678d6);
                for (int y = 0; y < 96; y++)
                    if (bar.getPixel(2, y) == active) {
                        colored++;
                        first = Math.min(first, y);
                        last = y;
                    }
                check(Math.abs(colored - 96 * remaining / 100) < 3, "battery proportion");
                if (remaining > 0) {
                    check(last >= 94, "battery bottom anchored");
                    check(Math.abs(first - 96 * (1 - remaining / 100)) < 3, "battery upper edge");
                } else check(colored == 0, "zero battery empty");
                bar.recycle();
            }
            runOnMainSync(
                    () -> {
                        LiquidSlider slider = new LiquidSlider(c);
                        QuotaRing ring = new QuotaRing(c, 1, new ThemeColors(c));
                        ThemeColors draft = new ThemeColors(0xff8758d1, false);
                        slider.palette(draft);
                        ring.palette(draft);
                        slider.setMax(100);
                        slider.setProgress(65);
                        Store.p(c).edit().putFloat("v1", 65).apply();
                        size(c, slider, 240, 56);
                        size(c, ring, 120, 120);
                        android.graphics.Bitmap before =
                                android.graphics.Bitmap.createBitmap(
                                        240, 120, android.graphics.Bitmap.Config.ARGB_8888);
                        android.graphics.Canvas canvas = new android.graphics.Canvas(before);
                        slider.draw(canvas);
                        ring.draw(canvas);
                        ThemeColors other = new ThemeColors(0xff267a65, false);
                        slider.palette(other);
                        ring.palette(other);
                        android.graphics.Bitmap after =
                                android.graphics.Bitmap.createBitmap(
                                        240, 120, android.graphics.Bitmap.Config.ARGB_8888);
                        canvas = new android.graphics.Canvas(after);
                        slider.draw(canvas);
                        ring.draw(canvas);
                        check(
                                !before.sameAs(after),
                                "draft palette changes actual custom-rendered pixels");
                        before.recycle();
                        after.recycle();
                    });
            runOnMainSync(
                    () -> {
                        LiquidSlider slider = new LiquidSlider(c);
                        slider.setMax(100);
                        size(c, slider, 240, 64);
                        for (int direction :
                                new int[] {View.LAYOUT_DIRECTION_LTR, View.LAYOUT_DIRECTION_RTL}) {
                            slider.setLayoutDirection(direction);
                            for (int endpoint : new int[] {0, 100}) {
                                float x =
                                        endpoint == 0
                                                ? slider.getPaddingLeft()
                                                : slider.getWidth() - slider.getPaddingRight();
                                if (direction == View.LAYOUT_DIRECTION_RTL)
                                    x = slider.getWidth() - x;
                                long now = android.os.SystemClock.uptimeMillis();
                                android.view.MotionEvent down =
                                        android.view.MotionEvent.obtain(
                                                now,
                                                now,
                                                android.view.MotionEvent.ACTION_DOWN,
                                                x,
                                                slider.getHeight() / 2,
                                                0);
                                slider.onTouchEvent(down);
                                down.recycle();
                                android.view.MotionEvent up =
                                        android.view.MotionEvent.obtain(
                                                now,
                                                now + 20,
                                                android.view.MotionEvent.ACTION_UP,
                                                x,
                                                slider.getHeight() / 2,
                                                0);
                                slider.onTouchEvent(up);
                                up.recycle();
                                check(
                                        slider.getProgress() == endpoint,
                                        "native touch reaches complete range");
                                slider.material.state(
                                        1, slider.getWidth() / 2f, slider.getHeight() / 2f);
                                android.graphics.Bitmap pixels =
                                        android.graphics.Bitmap.createBitmap(
                                                slider.getWidth(),
                                                slider.getHeight(),
                                                android.graphics.Bitmap.Config.ARGB_8888);
                                slider.draw(new android.graphics.Canvas(pixels));
                                for (int y = 0; y < pixels.getHeight(); y++) {
                                    check(
                                            pixels.getPixel(0, y) == 0
                                                    && pixels.getPixel(pixels.getWidth() - 1, y)
                                                            == 0,
                                            "capsule and shadow leave endpoint margin");
                                }
                                pixels.recycle();
                            }
                        }
                    });
            // Unknown is not 0%; failed request retains cached values and visible state.
            Store.p(c)
                    .edit()
                    .putInt("widget_mode", 2)
                    .remove("v1")
                    .putFloat("v2", 65)
                    .putLong("t2", 1)
                    .putLong("query_at", System.currentTimeMillis())
                    .putString("query_error", "network")
                    .apply();
            runOnMainSync(
                    () -> {
                        View v = QuotaWidget.render(c, 120, 80).apply(c, new FrameLayout(c));
                        size(c, v, 120, 80);
                        check(
                                ((TextView) v.findViewById(R.id.dual_value_0))
                                        .getText()
                                        .toString()
                                        .equals("—"),
                                "missing not zero");
                        check(
                                ((TextView) v.findViewById(R.id.dual_value_1))
                                        .getText()
                                        .toString()
                                        .equals("65%"),
                                "failed retains value");
                        check(
                                ((TextView) v.findViewById(R.id.dual_title_1))
                                        .getText()
                                        .toString()
                                        .contains("旧"),
                                "compact visible stale marker");
                    });
            for (Bundle options : new Bundle[] {new Bundle(), exactSizes()}) {
                RemoteViews responsive = QuotaWidget.responsive(c, options);
                Parcel p = Parcel.obtain();
                responsive.writeToParcel(p, 0);
                p.setDataPosition(0);
                RemoteViews copy = RemoteViews.CREATOR.createFromParcel(p);
                p.recycle();
                runOnMainSync(
                        () -> {
                            View v = copy.apply(c, new FrameLayout(c));
                            size(c, v, 120, 80);
                            check(
                                    v.findViewById(R.id.widget_root) != null,
                                    "responsive Parcel inflates");
                        });
            }
            result.putString(
                    "stream",
                    "PASS "
                            + count
                            + " native layout/value/frozen resize cases plus missing/failed data and responsive Parcel\n");
            finish(-1, result);
        } catch (Throwable e) {
            result.putString("stream", e.toString());
            finish(1, result);
        }
    }

    private static Bundle exactSizes() {
        Bundle b = new Bundle();
        java.util.ArrayList<SizeF> sizes = new java.util.ArrayList<>();
        sizes.add(new SizeF(120, 80));
        sizes.add(new SizeF(300, 180));
        b.putParcelableArrayList(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_SIZES, sizes);
        return b;
    }
}
