package com.shwan.quotaglass;

/** Stable settings routes; core navigation tabs have their own NavigationTabs ids. */
final class Routes {

    static final int ROOT = -1,
            ACCOUNT = 0,
            APPEARANCE = 1,
            PERMISSIONS = 2,
            ABOUT = 3,
            QUOTA_DETAIL = 4,
            WIDGET = 5,
            NOTIFICATIONS = 6,
            LIVE = 7,
            UPDATES = 8,
            LOW_ALERT = 9,
            SCOPE = 10,
            PRIVACY = 11,
            DISPLAY = 12,
            LEGACY_UPDATES = 13,
            STORAGE = 14;
    static final int CODEX_ACCOUNT = 1000, CLAUDE_ACCOUNT = 1001, GEMINI_ACCOUNT = 1002;

    private Routes() {}
}
