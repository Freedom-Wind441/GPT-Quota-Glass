package com.shwan.quotaglass;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** Storage management UI; private records and disposable cache are separate operations. */
final class QuotaStoragePage extends LinearLayout {

    private final MainActivity activity;

    private final TextView count, history, cache, total, status;

    private int request;

    private boolean busy;

    QuotaStoragePage(MainActivity a) {
        super(a);
        activity = a;
        setOrientation(VERTICAL);
        count = metric("当前账户记录");
        history = metric("全部记录占用");
        cache = metric("临时缓存");
        total = metric("应用占用（估算）");
        status = a.text("当前账户 · 90天 · 20万条", 13, a.muted);
        status.setPadding(0, a.dp(12), 0, a.dp(16));
        addView(status);
        a.button(this, "清空额度记录", () -> confirm(true));
        a.button(this, "清理临时缓存", () -> confirm(false));
        a.button(this, "刷新存储信息", this::reload, true);
    }

    private TextView metric(String label) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(VERTICAL);
        row.setPadding(0, activity.dp(12), 0, activity.dp(12));
        row.addView(activity.text(label, 17, activity.fg));
        TextView value = activity.text("—", 15, activity.muted);
        row.addView(value);
        addView(row);
        activity.divider(this);
        return value;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        reload();
    }

    @Override
    protected void onDetachedFromWindow() {
        request++;
        super.onDetachedFromWindow();
    }

    void reload() {
        int token = ++request;
        Context app = getContext().getApplicationContext();
        final String owner;
        final long generation;
        synchronized (Vault.class) {
            generation = QueryState.generation(app);
            owner = QuotaHistoryStore.currentAccount(app);
        }
        QuotaHistoryStore.execute(
                () -> {
                    try {
                        QuotaHistoryStore.Stats s;
                        synchronized (Vault.class) {
                            if (generation != QueryState.generation(app)
                                    || !owner.equals(QuotaHistoryStore.currentAccount(app))) return;
                            s = QuotaHistoryStore.stats(app);
                        }
                        post(
                                () -> {
                                    if (token != request || !isAttachedToWindow()) return;
                                    synchronized (Vault.class) {
                                        if (generation != QueryState.generation(app)
                                                || !owner.equals(
                                                        QuotaHistoryStore.currentAccount(app)))
                                            return;
                                    }
                                    count.setText(UiStrings.t(getContext(), s.records + " 条"));
                                    history.setText(bytes(s.historyBytes));
                                    cache.setText(bytes(s.cacheBytes));
                                    total.setText(bytes(s.appBytes));
                                    status.setText(UiStrings.t(getContext(), "当前账户 · 90天 · 20万条"));
                                });
                    } catch (RuntimeException e) {
                        post(
                                () -> {
                                    if (token == request && isAttachedToWindow())
                                        status.setText(
                                                UiStrings.t(getContext(), "存储信息读取失败，请检查存储空间后重试。"));
                                });
                    }
                });
    }

    private void confirm(boolean records) {
        if (busy) return;
        Context app = getContext().getApplicationContext();
        final String owner;
        final long generation;
        synchronized (Vault.class) {
            generation = QueryState.generation(app);
            owner = QuotaHistoryStore.currentAccount(app);
        }
        UiStyle.show(
                activity.dialogBuilder()
                        .setTitle(records ? "清空额度记录？" : "清理临时缓存？")
                        .setMessage(records ? "删除当前账户的额度历史，无法恢复。" : "清理可重新生成的临时文件。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton(
                                records ? "清空记录" : "清理缓存",
                                (d, w) -> clear(records, owner, generation)));
    }

    private void clear(boolean records, String owner, long generation) {
        busy = true;
        setActions(false);
        Context app = getContext().getApplicationContext();
        QuotaHistoryStore.execute(
                () -> {
                    boolean ok;
                    try {
                        ok =
                                records
                                        ? QuotaHistoryStore.clearForOwner(app, owner, generation)
                                        : QuotaHistoryStore.clearCache(app);
                    } catch (RuntimeException e) {
                        ok = false;
                    }
                    final boolean success = ok;
                    post(
                            () -> {
                                busy = false;
                                if (!isAttachedToWindow()) return;
                                setActions(true);
                                activity.toast(
                                        success ? (records ? "额度记录已清空" : "临时缓存已清理") : "清理未完成，请重试。");
                                reload();
                            });
                });
    }

    private void setActions(boolean enabled) {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v instanceof TextView && v != status) v.setEnabled(enabled);
        }
    }

    static String bytes(long value) {
        if (value < 1024) return value + " B";
        if (value < 1048576) return String.format(Locale.ROOT, "%.1f KB", value / 1024d);
        if (value < 1073741824) return String.format(Locale.ROOT, "%.1f MB", value / 1048576d);
        return String.format(Locale.ROOT, "%.2f GB", value / 1073741824d);
    }
}
