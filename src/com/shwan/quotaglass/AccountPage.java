package com.shwan.quotaglass;

import android.widget.LinearLayout;
import android.widget.TextView;

/** Page construction and local presentation. Navigation and lifecycle remain in the host. */
final class AccountPage {

    static void scopeInfo(MainActivity activityHost) {
        activityHost.info("额度范围", "Work / Codex · 5H / 本周\nGPT聊天 / 每月 · 手动记录");
    }

    static void account(MainActivity activityHost) {
        activityHost.accountGroup("账户与平台", "", 17);
        for (PlatformRegistry.Definition definition : PlatformRegistry.ALL)
            activityHost.row(
                    activityHost.page,
                    definition.name,
                    definition.status.apply(activityHost),
                    () -> {
                        activityHost
                                .prefs()
                                .edit()
                                .putString(PreferenceKeys.ACTIVE_PLATFORM, definition.id)
                                .apply();
                        activityHost.render();
                    });
        activityHost.platforms.definition().account.render(activityHost);
    }

    static void selectAccountPlatform(MainActivity activityHost, boolean claude) {
        if (activityHost.isClaude() == claude) return;
        activityHost
                .prefs()
                .edit()
                .putString(PreferenceKeys.ACTIVE_PLATFORM, claude ? "claude" : "codex")
                .apply();
        activityHost.render();
    }

    static void accountGroup(MainActivity activityHost, String name, String help, int helpSize) {
        TextView heading = activityHost.text(name, 17, activityHost.fg);
        heading.setTypeface(UiStyle.typeface(activityHost, true));
        heading.setPadding(0, activityHost.dp(20), 0, activityHost.dp(6));
        activityHost.page.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        TextView detail = activityHost.text(help, helpSize, activityHost.muted);
        detail.setLineSpacing(0, helpSize == 13 ? 18f / 13f : 22f / 17f);
        detail.setPadding(0, 0, 0, activityHost.dp(12));
        activityHost.page.addView(detail, new LinearLayout.LayoutParams(-1, -2));
    }

    static void accountAction(MainActivity activityHost, TextView action) {
        action.setTextSize(17);
        action.setPadding(
                activityHost.dp(16), activityHost.dp(12), activityHost.dp(16), activityHost.dp(12));
        action.setLineSpacing(0, 22f / 17f);
    }

    static void gemini(MainActivity activityHost) {
        activityHost.accountGroup("Gemini", "", 17);
        activityHost.primary(
                activityHost.page, "登录或切换 Gemini 账户", () -> activityHost.launchGemini(true, false));
        activityHost.button(
                activityHost.page, "刷新额度", () -> activityHost.launchGemini(false, false));
    }

    static void claude(MainActivity activityHost) {
        activityHost.accountGroup("Claude", "", 17);
        if (activityHost.platforms.claudeHome.reading != null) {
            TextView org = activityHost.text("组织", 15, activityHost.muted);
            org.setText(
                    UiStrings.t(activityHost, "组织")
                            + " · "
                            + activityHost.platforms.claudeHome.reading.organization);
            activityHost.page.addView(org);
        }
        String error = activityHost.claudeErrorText();
        if (!error.isEmpty())
            activityHost.page.addView(activityHost.text(error, 14, activityHost.accent));
        activityHost.primary(
                activityHost.page,
                activityHost.platforms.claudeHome.reading == null ? "连接 Claude" : "重新连接 Claude",
                () -> activityHost.openClaude(true));
        activityHost.button(activityHost.page, "管理 Claude 连接", () -> activityHost.manageClaude());
    }

    static void codex(MainActivity activityHost) {
        activityHost.accountGroup(
                "ChatGPT / Codex",
                QuotaText.authentication(
                        Store.snapshot(activityHost, System.currentTimeMillis())
                                .account
                                .authentication),
                17);
        activityHost.primary(
                activityHost.page,
                Vault.connected(activityHost) ? "重新连接账户" : "连接账户",
                () -> activityHost.login());
        activityHost.accountAction(
                (TextView) activityHost.page.getChildAt(activityHost.page.getChildCount() - 1));
        int supportedIndex = activityHost.page.getChildCount();
        activityHost.row(
                activityHost.page, "支持的额度", "Work / Codex", () -> activityHost.scopeInfo());
        LinearLayout supported =
                (LinearLayout)
                        ((LinearLayout) activityHost.page.getChildAt(supportedIndex)).getChildAt(0);
        ((TextView) supported.getChildAt(1)).setTextSize(15);
        if (Vault.connected(activityHost)) {
            activityHost.accountGroup("退出连接", "退出时清除当前额度与登录会话，历史记录保留。", 13);
            activityHost.button(
                    activityHost.page,
                    "退出连接",
                    () ->
                            UiStyle.show(
                                    activityHost
                                            .dialogBuilder()
                                            .setTitle("退出账户？")
                                            .setMessage("暂停自动查询并清除当前额度、登录 Cookie 和网页存储；历史记录保留在本机。")
                                            .setNegativeButton("取消", null)
                                            .setPositiveButton(
                                                    "退出",
                                                    (d, w) -> {
                                                        PlatformRegistry.session(
                                                                        activityHost, "codex")
                                                                .clear();
                                                        activityHost.render();
                                                        activityHost.toast("已退出");
                                                    })));
            TextView exit =
                    (TextView) activityHost.page.getChildAt(activityHost.page.getChildCount() - 1);
            activityHost.accountAction(exit);
            exit.setTag("theme:destructive");
            exit.setTextColor(0xffffffff);
            exit.setTypeface(UiStyle.typeface(activityHost, true));
            GlassMaterial.attach(exit, GlassMaterial.Role.DESTRUCTIVE, 28);
        }
    }
}
