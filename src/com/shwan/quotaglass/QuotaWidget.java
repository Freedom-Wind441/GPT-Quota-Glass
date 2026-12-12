package com.shwan.quotaglass;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;

import com.shwan.quotaglass.core.GeminiQuota;
import com.shwan.quotaglass.core.GeminiReading;
import com.shwan.quotaglass.core.QuotaSnapshot;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Platform adapter only: consumes existing Store and publishes bounded RemoteViews. */
public final class QuotaWidget extends AppWidgetProvider {

    private static final int MAX_VARIANTS = 16;

    private static final int[] CELLS = {R.id.widget_cell_0, R.id.widget_cell_1};

    private static final int[] TITLES = {R.id.dual_title_0, R.id.dual_title_1};

    private static final int[] VALUES = {R.id.dual_value_0, R.id.dual_value_1};

    private static final int[] METERS = {R.id.dual_meter_0, R.id.dual_meter_1};

    private static final int[] DETAILS = {R.id.dual_detail_0, R.id.dual_detail_1};

    private static final int[] GROUPS = {R.id.widget_group_0, R.id.widget_group_1};

    private static final int[] RINGS = {R.id.widget_ring_0, R.id.widget_ring_1};

    private static final int[] RING_VALUES = {R.id.widget_ring_value_0, R.id.widget_ring_value_1};

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        Store.frame(c, () -> update(c, m, id, options));
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        Store.frame(
                c,
                () -> {
                    for (int id : ids) update(c, m, id, m.getAppWidgetOptions(id));
                });
    }

    static RemoteViews responsive(Context c, Bundle options) {
        return Store.readFrame(c, () -> responsiveFrame(c, options));
    }

    @SuppressWarnings("deprecation")
    static RemoteViews responsiveFrame(Context c, Bundle options) {
        RequestArt images = new RequestArt(c, new WidgetAppearance(c));
        Map<SizeF, RemoteViews> views = new LinkedHashMap<>();
        ArrayList<SizeF> sizes =
                options == null
                        ? null
                        : Build.VERSION.SDK_INT >= 33
                                ? options.getParcelableArrayList(
                                        AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF.class)
                                : options.getParcelableArrayList(
                                        AppWidgetManager.OPTION_APPWIDGET_SIZES);
        if (sizes != null && !sizes.isEmpty() && sizes.size() <= MAX_VARIANTS) {
            for (SizeF size : sizes)
                if (size != null && size.getWidth() > 0 && size.getHeight() > 0)
                    views.put(
                            size,
                            render(
                                    c,
                                    Math.round(size.getWidth()),
                                    Math.round(size.getHeight()),
                                    true,
                                    images));
            if (!views.isEmpty()) return new RemoteViews(views);
        }
        // Launchers without a size list still provide portrait/landscape bounds.
        if (options != null) {
            int minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0),
                    maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
            int minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0),
                    maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            if (minW > 0 && maxW > 0 && minH > 0 && maxH > 0)
                return new RemoteViews(
                        render(c, maxW, minH, true, images), render(c, minW, maxH, true, images));
        }
        // Publish thresholds ahead of time. The host can switch/re-measure while
        // dragging without waiting for provider broadcasts or a network query.
        for (int width : WidgetLayoutPolicy.WIDTHS) {
            for (int height : WidgetLayoutPolicy.HEIGHTS) {
                views.put(new SizeF(width, height), render(c, width, height, true, images));
            }
        }
        return new RemoteViews(views);
    }

    static void update(Context c, AppWidgetManager m, int id, Bundle options) {
        try {
            m.updateAppWidget(id, responsive(c, options));
        } catch (RuntimeException failure) {
            Log.e(
                    "QuotaGlass",
                    "Widget update failed; preserving cached quota in native text",
                    failure);
            try {
                m.updateAppWidget(id, textFallback(c));
            } catch (RuntimeException fallbackFailure) {
                Log.e("QuotaGlass", "Widget fallback failed", fallbackFailure);
            }
        }
    }

    static RemoteViews textFallback(Context c) {
        return render(c, 220, 80, false, new RequestArt(c, new WidgetAppearance(c)));
    }

    static RemoteViews render(Context c, int width, int height) {
        return Store.readFrame(
                c,
                () -> render(c, width, height, true, new RequestArt(c, new WidgetAppearance(c))));
    }

    static RemoteViews render(Context c, int width, int height, WidgetAppearance appearance) {
        return Store.readFrame(
                c, () -> render(c, width, height, true, new RequestArt(c, appearance)));
    }

    private static RemoteViews render(
            Context c, int width, int height, boolean art, RequestArt images) {
        int[] selected = images.gemini ? images.slots : Store.selection(c, "widget");
        WidgetLayoutPolicy p =
                new WidgetLayoutPolicy(
                        width,
                        height,
                        c.getResources().getConfiguration().fontScale,
                        selected.length == 2);
        boolean rows = p.tiny || !art;
        boolean stack = p.stacked && !p.ring && !rows;
        int layout =
                rows
                        ? R.layout.widget_rows
                        : stack
                                ? R.layout.widget_vertical
                                : p.stacked ? R.layout.widget_stack : R.layout.widget_columns;
        RemoteViews v = new RemoteViews(c.getPackageName(), WidgetFonts.layout(c, layout));
        int inset = UiStyle.dp(c, p.padding);
        v.setViewPadding(R.id.widget_root, inset, inset, inset, inset);
        v.setColorStateList(
                R.id.widget_root,
                "setBackgroundTintList",
                ColorStateList.valueOf(images.appearance.surface));
        for (int n = 0; n < 2; n++) {
            v.setViewVisibility(CELLS[n], n < selected.length ? View.VISIBLE : View.GONE);
            if (n >= selected.length) continue;
            int scope = selected[n];
            GeminiQuota window = scope == 1 ? GeminiQuota.FIVE : GeminiQuota.WEEK;
            QuotaSnapshot.Period period =
                    images.gemini
                            ? window.display(images.reading, images.now)
                            : Store.period(c, scope);
            String freshness =
                    images.gemini
                            ? QuotaText.freshness(period, images.now)
                            : Store.freshness(c, scope);
            String value = images.gemini ? QuotaText.value(period) : percent(c, scope);
            String detail =
                    images.gemini
                            ? GeminiPresentation.reset(c, window, images.reading, images.now)
                            : brief(c, scope);
            QuotaSnapshot.Freshness state = period.freshness;
            boolean old =
                    state == QuotaSnapshot.Freshness.STALE
                            || state == QuotaSnapshot.Freshness.LAST_KNOWN_AFTER_FAILURE;
            String title =
                    images.gemini
                            ? (n == 0 ? "Gemini · " : "") + GeminiPresentation.title(c, window)
                            : tinyTitle(c, scope) + (UiStrings.english(c) ? " left" : "剩余");
            v.setTextViewText(
                    TITLES[n],
                    UiStrings.t(c, title + (old ? (UiStrings.english(c) ? "·old" : "·旧") : "")));
            v.setContentDescription(
                    GROUPS[n], UiStrings.t(c, title + "，剩余 " + value + "，" + freshness));
            if (rows || stack) {
                v.setTextViewText(VALUES[n], value);
                v.setViewVisibility(METERS[n], art ? View.VISIBLE : View.GONE);
                if (art) v.setImageViewBitmap(METERS[n], images.bar(scope, stack));
                if (stack) {
                    v.setViewVisibility(DETAILS[n], p.details ? View.VISIBLE : View.GONE);
                    v.setTextViewText(DETAILS[n], UiStrings.t(c, detail));
                }
            } else {
                v.setTextViewText(RING_VALUES[n], value);
                v.setViewVisibility(DETAILS[n], p.details ? View.VISIBLE : View.GONE);
                v.setInt(
                        RINGS[n],
                        "setImageLevel",
                        QuotaText.known(period)
                                ? (int) Math.round(QuotaText.percent(period)) * 100
                                : 0);
                v.setColorStateList(
                        RINGS[n],
                        "setImageTintList",
                        ColorStateList.valueOf(WidgetArt.progressColor(images.appearance.seed)));
                v.setTextViewText(DETAILS[n], UiStrings.t(c, detail));
            }
        }
        v.setOnClickPendingIntent(
                R.id.widget_root,
                images.gemini
                        ? GeminiSurfaces.target(c, false)
                        : PendingIntent.getActivity(
                                c,
                                0,
                                new Intent(c, MainActivity.class),
                                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        return v;
    }

    static String percent(Context c, int scope) {
        return Store.value(c, scope).replace(".0%", "%");
    }

    static String tinyTitle(Context c, int s) {
        long seconds =
                Store.period(c, s).durationSeconds.orElse(s == 1 ? 18000 : s == 2 ? 604800 : 0);
        if (s == 1 && seconds == 18000) return "5H";
        if (s == 2 && seconds == 604800) return UiStrings.english(c) ? "Wk" : "本周";
        if (s == 0) return UiStrings.english(c) ? "Chat" : "对话";
        if (s == 3) return UiStrings.english(c) ? "Mo" : "每月";
        return UiStrings.t(c, Store.shortTitle(c, s).replace("限额", ""));
    }

    static String brief(Context c, int scope) {
        long reset = Store.period(c, scope).resetAtMillis.orElse(0);
        if (Store.period(c, scope).freshness == QuotaSnapshot.Freshness.LAST_KNOWN_AFTER_FAILURE)
            return UiStrings.english(c) ? "Failed · saved value" : "查询失败·上次记录";
        if (Store.period(c, scope).freshness == QuotaSnapshot.Freshness.STALE)
            return UiStrings.english(c) ? "Older saved value" : "数据较旧·上次记录";
        if (reset == 0) return UiStrings.english(c) ? "Reset · —" : "重置 · —";
        long minutes = Math.max(1, (reset - System.currentTimeMillis() + 59999) / 60000);
        if (reset <= System.currentTimeMillis()) return UiStrings.t(c, "待查询确认");
        boolean en = UiStrings.english(c);
        String time;
        if (minutes >= 1440)
            time = minutes / 1440 + (en ? "d " : "天") + minutes % 1440 / 60 + (en ? "h" : "小时");
        else if (minutes >= 60)
            time = minutes / 60 + (en ? "h " : "小时") + minutes % 60 + (en ? "m" : "分");
        else time = minutes + (en ? "m" : "分");
        return en ? "Reset in " + time : time + "后重置";
    }

    /**
     * Per-update tiny immutable bar assets, shared by all responsive sizes; never retained
     * globally.
     */
    private static final class RequestArt {

        final Context context;

        final WidgetAppearance appearance;
        final boolean gemini;
        final int[] slots;
        final GeminiReading reading;
        final long now = System.currentTimeMillis();

        final Map<Integer, Bitmap> bars = new LinkedHashMap<>();

        RequestArt(Context c, WidgetAppearance a) {
            context = c;
            appearance = a;
            gemini = GeminiRefresh.selected(c);
            reading = gemini ? GeminiStore.published(c) : null;
            if (gemini) {
                GeminiQuota[] windows = GeminiSurfaces.windows(c, "widget");
                slots = new int[windows.length];
                for (int i = 0; i < windows.length; i++) slots[i] = windows[i].ordinal() + 1;
            } else slots = null;
        }

        Bitmap bar(int scope, boolean vertical) {
            int key = scope + (vertical ? 4 : 0);
            if (!bars.containsKey(key))
                bars.put(
                        key,
                        gemini
                                ? WidgetArt.ratioBar(
                                        (scope == 1 ? GeminiQuota.FIVE : GeminiQuota.WEEK)
                                                .display(reading, now)
                                                .remaining
                                                .orElse(0),
                                        vertical,
                                        appearance.seed)
                                : WidgetArt.bar(context, scope, vertical, appearance.seed));
            return bars.get(key);
        }
    }
}
