package com.shwan.quotaglass;

import com.shwan.quotaglass.core.PlatformSession;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/** One compile-time composition point for sessions, UI projections, routes and account controls. */
final class PlatformRegistry {

    interface Renderer {

        void render(MainActivity host);
    }

    static final List<Definition> ALL =
            Collections.unmodifiableList(
                    Arrays.asList(
                            new Definition(
                                    "codex",
                                    "ChatGPT / Codex",
                                    Routes.CODEX_ACCOUNT,
                                    -1,
                                    R.drawable.platform_openai,
                                    false,
                                    CodexSession::new,
                                    MainActivity::overview,
                                    MainActivity::recordsPage,
                                    h -> h.page.addView(new QuotaAnalysisPage(h)),
                                    AccountPage::codex,
                                    h ->
                                            QuotaText.connectionStatus(
                                                    Store.snapshot(h, System.currentTimeMillis())
                                                            .account
                                                            .authentication)),
                            new Definition(
                                    "claude",
                                    "Claude",
                                    Routes.CLAUDE_ACCOUNT,
                                    PlatformController.CLAUDE_REQUEST,
                                    R.drawable.platform_claude,
                                    false,
                                    ClaudeSession::new,
                                    MainActivity::claudeOverview,
                                    MainActivity::claudeRecordsPage,
                                    h -> h.claudeEmpty("暂无分析"),
                                    AccountPage::claude,
                                    h ->
                                            h.platforms.claudeHome.reading == null
                                                    ? "—"
                                                    : h.platforms.claudeHome.reading.organization),
                            new Definition(
                                    "gemini",
                                    "Gemini",
                                    Routes.GEMINI_ACCOUNT,
                                    PlatformController.GEMINI_REQUEST,
                                    R.drawable.platform_gemini,
                                    true,
                                    GeminiSession::new,
                                    MainActivity::geminiOverview,
                                    GeminiPresentation::records,
                                    h -> h.page.addView(h.text("Gemini · 暂无分析", 16, h.muted)),
                                    AccountPage::gemini,
                                    h ->
                                            h.platforms.geminiReading == null
                                                    ? "未连接"
                                                    : h.platforms.geminiReading.account)));

    static Definition definition(String id) {
        for (Definition item : ALL) if (item.id.equals(id)) return item;
        return ALL.get(0);
    }

    static PlatformSession session(MainActivity host, String id) {
        return host.platforms.session(id);
    }

    static final class Definition implements FeatureModule {

        final String id, name;
        final int route, icon;

        final int requestCode;

        final boolean shortcut;

        final Function<MainActivity, AndroidPlatformSession> factory;

        final Function<MainActivity, String> status;

        final Renderer home, records, analysis, account;

        Definition(
                String id,
                String name,
                int route,
                int requestCode,
                int icon,
                boolean shortcut,
                Function<MainActivity, AndroidPlatformSession> factory,
                Renderer home,
                Renderer records,
                Renderer analysis,
                Renderer account,
                Function<MainActivity, String> status) {
            this.id = id;
            this.name = name;
            this.route = route;
            this.requestCode = requestCode;
            this.icon = icon;
            this.shortcut = shortcut;
            this.factory = factory;
            this.home = home;
            this.records = records;
            this.analysis = analysis;
            this.account = account;
            this.status = status;
        }

        public String id() {
            return "platform." + id;
        }

        public String title() {
            return name;
        }

        public int route() {
            return route;
        }

        public Placement placement() {
            return Placement.ACCOUNT;
        }

        public void settings(FeatureUi ui) {
            ui.heading(name);
            ui.platformSession(id);
        }
    }

    private PlatformRegistry() {}
}
