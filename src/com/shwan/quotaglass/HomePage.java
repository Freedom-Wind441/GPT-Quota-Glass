package com.shwan.quotaglass;

import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.shwan.quotaglass.core.ClaudeReading;
import com.shwan.quotaglass.core.GeminiQuota;
import com.shwan.quotaglass.core.GeminiReading;
import com.shwan.quotaglass.core.QuotaHomeLayout;
import com.shwan.quotaglass.core.QuotaSnapshot;

import java.math.BigDecimal;

/** Page construction and local presentation. Navigation and lifecycle remain in the host. */
final class HomePage {

    static void geminiOverview(MainActivity activityHost) {
        GeminiReading reading = activityHost.platforms.geminiReading;
        long now = System.currentTimeMillis();
        LinearLayout meters = activityHost.block();
        boolean stack =
                activityHost.getResources().getConfiguration().screenWidthDp < 340
                        || activityHost.getResources().getConfiguration().fontScale > 1.25f;
        meters.setOrientation(stack ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        for (GeminiQuota window : GeminiQuota.values()) {
            QuotaSnapshot.Period period = window.display(reading, now);
            LinearLayout cell = new GlassLayout(activityHost);
            cell.setOrientation(LinearLayout.VERTICAL);
            int padding = activityHost.dp(16);
            cell.setPadding(padding, padding, padding, padding);
            cell.setTag("theme:card");
            GlassMaterial.attach(cell, GlassMaterial.Role.CARD, 22);
            LinearLayout.LayoutParams cp =
                    stack
                            ? new LinearLayout.LayoutParams(-1, -2)
                            : new LinearLayout.LayoutParams(0, -1, 1);
            if (window == GeminiQuota.WEEK) {
                if (stack) cp.topMargin = activityHost.dp(12);
                else cp.leftMargin = activityHost.dp(12);
            }
            meters.addView(cell, cp);
            TextView title =
                    activityHost.text(
                            GeminiPresentation.title(activityHost, window)
                                    + " · "
                                    + UiStrings.t(activityHost, "剩余"),
                            15,
                            activityHost.muted);
            title.setGravity(Gravity.CENTER);
            cell.addView(title);
            FrameLayout ring = new FrameLayout(activityHost);
            cell.addView(
                    ring, new LinearLayout.LayoutParams(-1, activityHost.dp(stack ? 180 : 142)));
            int id = -1 - window.ordinal();
            QuotaRing graphic = new QuotaRing(activityHost, id, activityHost.colors, period);
            ring.addView(graphic, new FrameLayout.LayoutParams(-1, -1));
            TextView amount = activityHost.text("", 34, activityHost.fg);
            amount.setTypeface(UiStyle.typeface(activityHost, true));
            amount.setGravity(Gravity.CENTER);
            amount.setMaxLines(1);
            amount.setAutoSizeTextTypeUniformWithConfiguration(
                    20, 34, 1, TypedValue.COMPLEX_UNIT_SP);
            ring.addView(amount, new FrameLayout.LayoutParams(-1, -1));
            graphic.bindLabel(amount);
            if (activityHost.refreshRings != null)
                graphic.transitionFrom(activityHost.refreshRings.get(id));
            cell.addView(
                    activityHost.text(
                            GeminiPresentation.reset(activityHost, window, reading, now),
                            13,
                            activityHost.muted));
        }
        if (reading != null) {
            activityHost.page.addView(
                    activityHost.text(
                            QuotaText.freshness(GeminiQuota.FIVE.display(reading, now), now),
                            13,
                            activityHost.muted));
        }
        MonitorSettings.home(activityHost, activityHost.page);
        if (activityHost.platforms.geminiFailure != null)
            activityHost.page.addView(
                    activityHost.text(
                            GeminiWebActivity.errorText(activityHost.platforms.geminiFailure),
                            14,
                            activityHost.accent));
        activityHost.primary(
                activityHost.page,
                activityHost.platforms.geminiPending ? "查询中…" : "刷新额度",
                () -> activityHost.launchGemini(false, false));
        activityHost
                .page
                .getChildAt(activityHost.page.getChildCount() - 1)
                .setEnabled(!activityHost.platforms.geminiPending);
        activityHost.button(
                activityHost.page, "登录或切换 Gemini 账户", () -> activityHost.launchGemini(true, false));
    }

    static void quotaDetail(MainActivity activityHost) {
        LinearLayout b = activityHost.block();
        activityHost.meter(b, activityHost.sectionScope, 44);
        activityHost.primary(
                b, activityHost.querying ? "查询中…" : "刷新额度", () -> activityHost.query());
        b.getChildAt(b.getChildCount() - 1).setEnabled(!activityHost.querying);
        activityHost.queryButtons.add((TextView) b.getChildAt(b.getChildCount() - 1));
        ((TextView) b.getChildAt(b.getChildCount() - 1))
                .setId(activityHost.semanticId("query." + activityHost.platforms.definition().id));
        activityHost.button(b, "手动记录", () -> activityHost.manual(), true);
        TextView manualAction = (TextView) b.getChildAt(b.getChildCount() - 1);
        LinearLayout.LayoutParams manualParams =
                (LinearLayout.LayoutParams) manualAction.getLayoutParams();
        manualParams.topMargin = activityHost.dp(8);
        manualAction.setLayoutParams(manualParams);
        activityHost.row(
                b,
                "账户连接",
                Vault.connected(activityHost) ? "已连接" : "未连接",
                () -> activityHost.openSection(Routes.ACCOUNT));
    }

    static void meter(MainActivity activityHost, LinearLayout b, int scope, int size) {
        TextView label =
                activityHost.text(Store.shortTitle(activityHost, scope), 15, activityHost.muted);
        b.addView(label);
        TextView value = activityHost.text(Store.value(activityHost, scope), size, activityHost.fg);
        value.setTypeface(UiStyle.typeface(activityHost, true));
        value.setMaxLines(1);
        value.setAutoSizeTextTypeUniformWithConfiguration(22, size, 1, TypedValue.COMPLEX_UNIT_SP);
        b.addView(
                value,
                new LinearLayout.LayoutParams(
                        -1,
                        Math.max(
                                activityHost.dp(size + 20),
                                SystemTextMetrics.lineHeight(value) + activityHost.dp(8))));
        QuotaMeter meter = new QuotaMeter(activityHost, scope, activityHost.colors);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, activityHost.dp(12));
        p.topMargin = activityHost.dp(8);
        p.bottomMargin = activityHost.dp(12);
        b.addView(meter, p);
        TextView fresh =
                activityHost.text(Store.freshness(activityHost, scope), 13, activityHost.muted);
        activityHost.freshTexts.put(fresh, scope);
        b.addView(fresh);
        if (Store.period(activityHost, scope).resetAtMillis.isPresent()) {
            TextView reset =
                    activityHost.text(Store.reset(activityHost, scope), 13, activityHost.muted);
            activityHost.resetTexts.put(reset, scope);
            b.addView(reset);
        }
    }

    static void overview(MainActivity activityHost) {
        LinearLayout meters = activityHost.block();
        boolean stack =
                activityHost.getResources().getConfiguration().screenWidthDp < 340
                        || activityHost.getResources().getConfiguration().fontScale > 1.25f;
        meters.setOrientation(stack ? 1 : 0);
        int[] scopes = {
            Store.scope(activityHost.uiContext()), Store.second(activityHost.uiContext())
        };
        for (int i = 0; i < scopes.length; i++) {
            LinearLayout cell = new GlassLayout(activityHost);
            cell.setOrientation(1);
            cell.setPadding(
                    activityHost.dp(16),
                    activityHost.dp(18),
                    activityHost.dp(16),
                    activityHost.dp(18));
            cell.setTag("theme:card");
            GlassMaterial.attach(cell, GlassMaterial.Role.CARD, 22);
            LinearLayout.LayoutParams cp =
                    stack
                            ? new LinearLayout.LayoutParams(-1, -2)
                            : new LinearLayout.LayoutParams(0, -1, 1);
            if (i > 0) {
                if (stack) cp.topMargin = activityHost.dp(12);
                else cp.leftMargin = activityHost.dp(12);
            }
            meters.addView(cell, cp);
            int scope = scopes[i];
            TextView label =
                    activityHost.text(
                            Store.shortTitle(activityHost, scope), 15, activityHost.muted);
            label.setGravity(Gravity.CENTER);
            cell.addView(label);
            FrameLayout ring = new FrameLayout(activityHost);
            LinearLayout.LayoutParams rp =
                    new LinearLayout.LayoutParams(-1, activityHost.dp(stack ? 180 : 142));
            rp.topMargin = activityHost.dp(8);
            rp.bottomMargin = activityHost.dp(12);
            cell.addView(ring, rp);
            QuotaRing quotaRing = new QuotaRing(activityHost, scope, activityHost.colors);
            ring.addView(quotaRing, new FrameLayout.LayoutParams(-1, -1));
            TextView value =
                    activityHost.text(
                            RingPolicy.label(
                                    QuotaText.known(Store.period(activityHost, scope)),
                                    QuotaText.percent(Store.period(activityHost, scope))),
                            34,
                            activityHost.fg);
            value.setTypeface(UiStyle.typeface(activityHost, true));
            value.setGravity(Gravity.CENTER);
            value.setIncludeFontPadding(false);
            value.setPadding(activityHost.dp(14), 0, activityHost.dp(14), 0);
            value.setMaxLines(1);
            value.setAutoSizeTextTypeUniformWithConfiguration(
                    22, 34, 1, TypedValue.COMPLEX_UNIT_SP);
            FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER);
            vp.setMargins(
                    activityHost.dp(8), activityHost.dp(8), activityHost.dp(8), activityHost.dp(8));
            ring.addView(value, vp);
            quotaRing.bindLabel(value);
            if (activityHost.refreshRings != null)
                quotaRing.transitionFrom(activityHost.refreshRings.get(scope));
            TextView updated =
                    activityHost.text(Store.freshness(activityHost, scope), 12, activityHost.muted);
            activityHost.freshTexts.put(updated, scope);
            cell.addView(updated);
            TextView reset =
                    activityHost.text(Store.reset(activityHost, scope), 13, activityHost.muted);
            activityHost.resetTexts.put(reset, scope);
            cell.addView(reset);
            cell.setContentDescription(
                    UiStrings.t(
                            activityHost,
                            Store.shortTitle(activityHost, scope)
                                    + "，"
                                    + Store.value(activityHost, scope)));
            cell.setId(activityHost.semanticId("period.codex." + scope));
            cell.setFocusable(true);
            UiHaptics.bind(
                    cell,
                    v -> {
                        activityHost.sectionScope = scope;
                        activityHost.openSection(4);
                    });
        }
        MonitorSettings.home(activityHost, activityHost.page);
        LinearLayout actions = activityHost.block();
        activityHost.homePrimary(
                actions, activityHost.querying ? "查询中…" : "刷新额度", () -> activityHost.query());
        actions.getChildAt(actions.getChildCount() - 1).setEnabled(!activityHost.querying);
        activityHost.queryButtons.add((TextView) actions.getChildAt(actions.getChildCount() - 1));
        ((TextView) actions.getChildAt(actions.getChildCount() - 1))
                .setId(activityHost.semanticId("query." + activityHost.platforms.definition().id));
        TextView next = activityHost.text(Store.next(activityHost), 12, activityHost.muted);
        next.setGravity(Gravity.CENTER);
        actions.addView(next);
        QuotaSnapshot.Error state = Store.snapshot(activityHost, System.currentTimeMillis()).error;
        String error = FailureAdvice.key(state);
        if (!error.isEmpty()) {
            actions.addView(
                    activityHost.text(FailureAdvice.message(state), 14, activityHost.accent));
            activityHost.button(
                    actions,
                    FailureAdvice.action(error),
                    () -> {
                        if (error.equals("auth")
                                || error.equals("expired")
                                || error.equals("unknown")
                                || error.equals("missing")) activityHost.login();
                        else if (error.equals("network") || error.equals("timeout"))
                            activityHost.query();
                        else activityHost.info("查询失败", FailureAdvice.hint(error));
                    });
        } else if (!Vault.connected(activityHost))
            activityHost.button(actions, "连接 ChatGPT", () -> activityHost.login());
        activityHost.button(
                actions,
                "手动记录 · " + Store.shortTitle(Store.scope(activityHost.uiContext())),
                () -> activityHost.manual(),
                true);
    }

    static void homePlatformChooser(MainActivity activityHost) {
        LinearLayout choice = new GlassLayout(activityHost);
        choice.setOrientation(LinearLayout.HORIZONTAL);
        choice.setGravity(Gravity.CENTER_VERTICAL);
        choice.setPadding(
                activityHost.dp(14), activityHost.dp(8), activityHost.dp(14), activityHost.dp(8));
        choice.setMinimumHeight(activityHost.dp(48));
        GlassMaterial.attach(choice, GlassMaterial.Role.HOME_BUTTON, 28);
        ImageView icon = new ImageView(activityHost);
        icon.setImageResource(activityHost.platforms.definition().icon);
        icon.setTag("theme:home-icon");
        icon.setColorFilter(Color.WHITE);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        choice.addView(
                icon, new LinearLayout.LayoutParams(activityHost.dp(20), activityHost.dp(20)));
        TextView label =
                activityHost.text(activityHost.activePlatformName() + " ▾", 16, activityHost.fg);
        label.setTag("theme:home-foreground");
        label.setTextColor(Color.WHITE);
        label.setTypeface(UiStyle.typeface(activityHost, true));
        label.setPadding(activityHost.dp(10), 0, 0, 0);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        choice.addView(label, new LinearLayout.LayoutParams(-2, -2));
        choice.setContentDescription(
                UiStrings.t(activityHost, "更换平台") + " · " + activityHost.activePlatformName());
        choice.setFocusable(true);
        choice.setAccessibilityDelegate(
                new View.AccessibilityDelegate() {

                    @Override
                    public void onInitializeAccessibilityNodeInfo(
                            View v, AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(v, info);
                        info.setClassName("android.widget.Button");
                    }
                });
        UiHaptics.bind(choice, v -> activityHost.choosePlatform());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = activityHost.dp(12);
        lp.bottomMargin = activityHost.dp(4);
        activityHost.page.addView(choice, lp);
    }

    static void claudeEmpty(MainActivity activityHost, String label) {
        activityHost.page.addView(activityHost.text("Claude · " + label, 16, activityHost.muted));
    }

    static void claudeRecordsPage(MainActivity activityHost) {
        activityHost.page.addView(activityHost.text("Claude · 用量记录", 14, activityHost.muted));
        if (activityHost.platforms.claudeHome.reading != null) {
            TextView org = activityHost.text("组织", 14, activityHost.muted);
            org.setText(
                    UiStrings.t(activityHost, "组织")
                            + " · "
                            + activityHost.platforms.claudeHome.reading.organization);
            activityHost.page.addView(org);
        }
        String error = activityHost.claudeErrorText();
        if (!error.isEmpty())
            activityHost.page.addView(activityHost.text(error, 14, activityHost.accent));
        if (activityHost.platforms.claudeHistoryError)
            activityHost.page.addView(activityHost.text("记录保存失败", 14, activityHost.accent));
        if (activityHost.platforms.claudeHistory == null
                || activityHost.platforms.claudeHistory.size() == 0) {
            activityHost.page.addView(
                    activityHost.text(
                            activityHost.platforms.claudeHistory == null ? "请刷新记录" : "暂无记录",
                            16,
                            activityHost.muted));
            activityHost.button(activityHost.page, "刷新额度", () -> activityHost.openClaude(false));
            return;
        }
        for (int i = 0; i < activityHost.platforms.claudeHistory.size(); i++) {
            String window =
                    activityHost.platforms.claudeHistory.window(i) == 1
                            ? "5H"
                            : UiStrings.t(activityHost, "本周");
            double used = activityHost.platforms.claudeHistory.used(i);
            String number =
                    new BigDecimal(Double.toString(used)).stripTrailingZeros().toPlainString()
                            + "%";
            LinearLayout line = new LinearLayout(activityHost);
            line.setOrientation(LinearLayout.VERTICAL);
            line.setPadding(0, activityHost.dp(10), 0, activityHost.dp(10));
            line.addView(
                    activityHost.text(
                            window + " · " + UiStrings.t(activityHost, "已用") + " " + number,
                            16,
                            activityHost.fg));
            String when = Store.time(activityHost.platforms.claudeHistory.at(i));
            long reset = activityHost.platforms.claudeHistory.reset(i);
            line.addView(
                    activityHost.text(
                            when
                                    + (reset > 0
                                            ? " · "
                                                    + UiStrings.t(activityHost, "重置")
                                                    + " "
                                                    + Store.time(reset)
                                            : ""),
                            13,
                            activityHost.muted));
            activityHost.page.addView(line);
            if (i + 1 < activityHost.platforms.claudeHistory.size())
                activityHost.divider(activityHost.page);
        }
    }

    static void claudeOverview(MainActivity activityHost) {
        ClaudeReading claudeReading = activityHost.platforms.claudeHome.reading;
        if (claudeReading == null)
            activityHost.page.addView(activityHost.text("暂无额度", 20, activityHost.fg));
        else {
            TextView org = activityHost.text("组织", 15, activityHost.muted);
            org.setText(UiStrings.t(activityHost, "组织") + " · " + claudeReading.organization);
            activityHost.page.addView(org);
            LinearLayout meters = activityHost.block();
            boolean stack =
                    QuotaHomeLayout.stack(
                            activityHost.getResources().getConfiguration().screenWidthDp,
                            activityHost.getResources().getConfiguration().fontScale);
            meters.setOrientation(stack ? 1 : 0);
            activityHost.claudeMeter(
                    meters, "5H", claudeReading.fiveUsed, claudeReading.fiveReset, stack, false);
            activityHost.claudeMeter(
                    meters, "本周", claudeReading.weekUsed, claudeReading.weekReset, stack, true);
            activityHost.page.addView(
                    activityHost.text(
                            "更新 · " + Store.time(claudeReading.observedAt),
                            13,
                            activityHost.muted));
        }
        String error = activityHost.claudeErrorText();
        if (!error.isEmpty())
            activityHost.page.addView(activityHost.text(error, 14, activityHost.accent));
        LinearLayout actions = activityHost.block();
        activityHost.homePrimary(actions, "刷新额度", () -> activityHost.openClaude(false));
        activityHost.button(
                actions,
                claudeReading == null ? "连接 Claude" : "重新连接 Claude",
                () -> activityHost.openClaude(true));
    }

    static String claudeErrorText(MainActivity activityHost) {
        switch (activityHost.platforms.claudeHome.error) {
            case NEED_LOGIN:
                return "请先登录 Claude";
            case EXPIRED:
                return "登录已失效，请重新登录";
            case BLOCKED:
                return "访问被拒绝或需要网页验证";
            case RATE_LIMIT:
                return "请求过于频繁，请稍后重试";
            case NETWORK:
                return "网络异常";
            case PAYLOAD:
                return "用量数据不可用";
            case SERVER:
                return "服务暂不可用";
            case UNKNOWN:
                return "查询失败";
            default:
                return "";
        }
    }

    static void claudeMeter(
            MainActivity activityHost,
            LinearLayout parent,
            String label,
            double used,
            long reset,
            boolean stack,
            boolean second) {
        LinearLayout card = new GlassLayout(activityHost);
        card.setOrientation(1);
        card.setPadding(
                activityHost.dp(18), activityHost.dp(14), activityHost.dp(18), activityHost.dp(14));
        GlassMaterial.attach(card, GlassMaterial.Role.CARD, 22);
        String value =
                used < 0
                        ? "—"
                        : new BigDecimal(Double.toString(used)).stripTrailingZeros().toPlainString()
                                + "%";
        card.addView(activityHost.text(label, 15, activityHost.muted));
        card.addView(activityHost.text(value, 28, activityHost.fg));
        card.addView(
                activityHost.text(
                        "重置 · " + (reset > 0 ? Store.time(reset) : "—"), 13, activityHost.muted));
        LinearLayout.LayoutParams lp =
                stack
                        ? new LinearLayout.LayoutParams(-1, -2)
                        : new LinearLayout.LayoutParams(0, -2, 1);
        if (second) {
            if (stack) lp.topMargin = activityHost.dp(12);
            else lp.leftMargin = activityHost.dp(12);
        }
        parent.addView(card, lp);
    }

    static boolean refreshAnalysis(MainActivity activityHost, View view) {
        if (view instanceof QuotaAnalysisPage) {
            ((QuotaAnalysisPage) view).reload();
            return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                if (activityHost.refreshAnalysis(group.getChildAt(i))) return true;
        }
        return false;
    }

    static boolean refreshRecords(MainActivity activityHost, View view) {
        if (view instanceof QuotaRecordsPage) {
            ((QuotaRecordsPage) view).reload();
            return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                if (activityHost.refreshRecords(group.getChildAt(i))) return true;
        }
        return false;
    }

    static void recordsPage(MainActivity activityHost) {
        activityHost.recordsAppearanceKey = activityHost.settingsAppearance();
        QuotaRecordsPage records = new QuotaRecordsPage(activityHost, activityHost.recordsSeven);
        RecordsRangeSelector ranges =
                new RecordsRangeSelector(
                        activityHost,
                        activityHost.recordsSeven,
                        seven -> {
                            if (activityHost.paging
                                    || activityHost.previewScroll != null
                                    || !activityHost.inCurrent(records)) return false;
                            activityHost.recordsSeven = seven;
                            records.range(seven);
                            return true;
                        });
        LinearLayout.LayoutParams rangeParams = new LinearLayout.LayoutParams(-1, -2);
        rangeParams.topMargin = activityHost.dp(14);
        rangeParams.bottomMargin = activityHost.dp(8);
        activityHost.page.addView(ranges, rangeParams);
        activityHost.page.addView(records);
        activityHost.button(
                activityHost.page,
                activityHost.querying ? "查询中…" : "刷新额度",
                () -> activityHost.query());
        TextView refresh =
                (TextView) activityHost.page.getChildAt(activityHost.page.getChildCount() - 1);
        refresh.setEnabled(!activityHost.querying);
        activityHost.queryButtons.add(refresh);
        (refresh).setId(activityHost.semanticId("query." + activityHost.platforms.definition().id));
    }
}
