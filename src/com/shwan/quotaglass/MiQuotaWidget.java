package com.shwan.quotaglass;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.util.Log;
import android.widget.RemoteViews;

import com.shwan.quotaglass.core.GeminiQuota;
import com.shwan.quotaglass.core.GeminiReading;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Xiaomi widget process consumes only a private display snapshot, never credentials. */
public final class MiQuotaWidget extends AppWidgetProvider {

    private static final String EXPOSURE = "miui.appwidget.action.APPWIDGET_UPDATE";

    private static final String FILE = "mi-widget-display-v1";

    private static File file(Context c) {
        return new File(c.getFilesDir(), FILE);
    }

    private interface LockedAction {

        void run() throws IOException;
    }

    private static void withLock(Context c, LockedAction action) {
        try (RandomAccessFile lock =
                        new RandomAccessFile(
                                new File(c.getFilesDir(), "mi-widget-display.lock"), "rw");
                FileChannel channel = lock.getChannel();
                FileLock held = channel.lock()) {
            action.run();
        } catch (IOException | RuntimeException e) {
            Log.w("QuotaGlass", "Xiaomi widget lock unavailable", e);
        }
    }

    static void invalidate(Context c) {
        withLock(
                c,
                () -> {
                    file(c).delete();
                    updateAll(c, null);
                });
    }

    /** Called in the main process under the same Store snapshot as other surfaces. */
    static void publish(Context c) {
        long firstAt = Store.period(c, 1).observedAtMillis.orElse(0);
        long secondAt = Store.period(c, 2).observedAtMillis.orElse(0);
        long oldest =
                firstAt == 0 ? secondAt : secondAt == 0 ? firstAt : Math.min(firstAt, secondAt);
        ThemeColors palette = new ThemeColors(c);
        int surface = palette.tint | 0xff000000;
        int foreground = palette.readableOn(palette.fg, surface);
        int muted = palette.readableOn(palette.muted, surface);
        boolean gemini = GeminiRefresh.selected(c);
        GeminiReading reading = gemini ? GeminiStore.published(c) : null;
        long now = System.currentTimeMillis();
        MiWidgetSnapshot snapshot =
                gemini
                        ? new MiWidgetSnapshot(
                                "Gemini · 5H",
                                QuotaText.value(GeminiQuota.FIVE.display(reading, now)),
                                GeminiPresentation.title(c, GeminiQuota.WEEK),
                                QuotaText.value(GeminiQuota.WEEK.display(reading, now)),
                                reading == null ? 0 : reading.observedAt,
                                surface,
                                foreground,
                                muted)
                        : new MiWidgetSnapshot(
                                UiStrings.t(c, Store.shortTitle(c, 1)),
                                Store.value(c, 1),
                                UiStrings.t(c, Store.shortTitle(c, 2)),
                                Store.value(c, 2),
                                oldest,
                                surface,
                                foreground,
                                muted);
        withLock(
                c,
                () -> {
                    File temp = null;
                    try {
                        temp = File.createTempFile("mi-widget-", ".tmp", c.getFilesDir());
                        try (FileOutputStream out = new FileOutputStream(temp)) {
                            out.write(snapshot.encode());
                            out.flush();
                            out.getFD().sync();
                        }
                        if (!temp.renameTo(file(c)))
                            throw new IOException("snapshot rename failed");
                        updateAll(c, snapshot);
                    } catch (IOException | RuntimeException failure) {
                        if (temp != null) temp.delete();
                        file(c).delete();
                        updateAll(c, null);
                        Log.w("QuotaGlass", "Xiaomi widget snapshot unavailable", failure);
                    }
                });
    }

    private static MiWidgetSnapshot read(Context c) {
        try (FileInputStream in = new FileInputStream(file(c));
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[512];
            int n, total = 0;
            while ((n = in.read(chunk)) != -1) {
                total += n;
                if (total > 4096) return null;
                out.write(chunk, 0, n);
            }
            return MiWidgetSnapshot.decode(out.toByteArray());
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private static RemoteViews render(Context c, MiWidgetSnapshot s) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.mi_widget);
        if (s != null && s.hasPalette) {
            v.setColorStateList(
                    R.id.mi_widget_root,
                    "setBackgroundTintList",
                    ColorStateList.valueOf(s.surface));
            v.setTextColor(R.id.mi_title_1, s.muted);
            v.setTextColor(R.id.mi_title_2, s.muted);
            v.setTextColor(R.id.mi_value_1, s.foreground);
            v.setTextColor(R.id.mi_value_2, s.foreground);
            v.setTextColor(R.id.mi_updated, s.muted);
        }
        v.setTextViewText(R.id.mi_title_1, s == null ? "5H" : s.firstTitle);
        v.setTextViewText(R.id.mi_value_1, s == null ? "—" : s.firstValue);
        v.setTextViewText(
                R.id.mi_title_2, s == null ? c.getString(R.string.mi_widget_week) : s.secondTitle);
        v.setTextViewText(R.id.mi_value_2, s == null ? "—" : s.secondValue);
        String stamp =
                s == null || s.observedAt <= 0
                        ? "—"
                        : new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                                .format(new Date(s.observedAt));
        v.setTextViewText(R.id.mi_updated, c.getString(R.string.mi_widget_asof, stamp));
        v.setOnClickPendingIntent(
                R.id.mi_widget_root,
                PendingIntent.getActivity(
                        c,
                        0,
                        new Intent(c, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        return v;
    }

    private static void updateAll(Context c, MiWidgetSnapshot s) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m.getAppWidgetIds(new ComponentName(c, MiQuotaWidget.class));
            if (ids != null && ids.length > 0) m.updateAppWidget(ids, render(c, s));
        } catch (RuntimeException e) {
            Log.w("QuotaGlass", "Xiaomi widget update failed", e);
        }
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager manager, int[] ids) {
        // Enumerate owned IDs: external broadcasts cannot select unrelated widgets.
        withLock(c, () -> updateAll(c, read(c)));
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        if (intent != null && EXPOSURE.equals(intent.getAction()))
            withLock(c, () -> updateAll(c, read(c)));
        else super.onReceive(c, intent);
    }
}
