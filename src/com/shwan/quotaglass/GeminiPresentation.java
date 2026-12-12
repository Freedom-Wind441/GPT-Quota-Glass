package com.shwan.quotaglass;

import android.content.Context;
import android.widget.LinearLayout;

import com.shwan.quotaglass.core.GeminiQuota;
import com.shwan.quotaglass.core.GeminiReading;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.OptionalDouble;

final class GeminiPresentation {

    static String title(Context c, GeminiQuota window) {
        return window == GeminiQuota.FIVE ? "5H" : UiStrings.t(c, "本周");
    }

    static String reset(Context c, GeminiQuota window, GeminiReading reading, long now) {
        if (window.expired(reading, now)) return UiStrings.t(c, "待查询确认");
        if (window.reset(reading) == 0 && !window.resetLabel(reading).isEmpty())
            return UiStrings.t(c, "重置") + " · " + window.resetLabel(reading);
        return UiStrings.t(c, QuotaText.reset(window.display(reading, now), now));
    }

    static String remaining(Context c, GeminiQuota window, GeminiReading reading, long now) {
        return title(c, window) + " " + QuotaText.value(window.display(reading, now));
    }

    static String points(Context c, double value) {
        return ActivityUsageFormat.percent(value) + (UiStrings.english(c) ? " pp" : " 个百分点");
    }

    static void records(MainActivity host) {
        host.page.addView(
                new RecordsRangeSelector(
                        host,
                        host.recordsSeven,
                        seven -> {
                            if (host.recordsSeven == seven) return false;
                            host.recordsSeven = seven;
                            host.render();
                            return true;
                        }));
        GeminiReading reading = host.platforms.geminiReading;
        if (reading == null) {
            host.page.addView(host.text("暂无记录", 15, host.muted));
            return;
        }
        ZoneId zone = ZoneId.systemDefault();
        long start =
                LocalDate.now(zone)
                        .minusDays(host.recordsSeven ? 6 : 0)
                        .atStartOfDay(zone)
                        .toInstant()
                        .toEpochMilli();
        List<GeminiReading> rows = GeminiStore.observations(host, reading);
        LinearLayout header = host.block();
        header.addView(host.text("本机观测消耗", 17, host.fg));
        for (GeminiQuota window : GeminiQuota.values()) {
            double total = 0;
            boolean measured = false;
            for (int i = 1; i < rows.size(); i++) {
                if (rows.get(i - 1).observedAt < start) continue;
                OptionalDouble delta = window.consumed(rows.get(i - 1), rows.get(i));
                if (delta.isPresent()) {
                    total += delta.getAsDouble();
                    measured = true;
                }
            }
            header.addView(
                    host.text(
                            title(host, window) + " · " + (measured ? points(host, total) : "—"),
                            14,
                            host.fg));
        }
        int first = rows.size() - 1;
        while (first >= 0 && rows.get(first).observedAt >= start) first--;
        if (first == rows.size() - 1) {
            host.page.addView(host.text("暂无记录", 15, host.muted));
            return;
        }
        // Keep view creation bounded even with 5-minute background sampling.
        int maxRows = Math.min(rows.size() - 1 - first, host.platforms.geminiRecordLimit);
        LinearLayout list = host.block();
        for (int i = rows.size() - 1; i >= rows.size() - maxRows; i--) {
            GeminiReading row = rows.get(i);
            list.addView(host.text(Store.time(row.observedAt), 14, host.muted));
            StringBuilder values = new StringBuilder();
            for (GeminiQuota window : GeminiQuota.values()) {
                if (values.length() > 0) values.append("   ·   ");
                OptionalDouble left = window.remaining(row);
                values.append(title(host, window))
                        .append(' ')
                        .append(
                                left.isPresent()
                                        ? ActivityUsageFormat.percent(left.getAsDouble() * 100)
                                                + "%"
                                        : "—");
                if (i > 0 && rows.get(i - 1).observedAt >= start) {
                    OptionalDouble delta = window.consumed(rows.get(i - 1), row);
                    if (delta.isPresent() && delta.getAsDouble() > 0)
                        values.append(" (−").append(points(host, delta.getAsDouble())).append(')');
                }
            }
            list.addView(host.text(values.toString(), 15, host.fg));
        }
        if (maxRows < rows.size() - 1 - first)
            host.button(
                    list,
                    "加载更多",
                    () -> {
                        host.platforms.geminiRecordLimit += 30;
                        host.render();
                    });
    }

    private GeminiPresentation() {}
}
