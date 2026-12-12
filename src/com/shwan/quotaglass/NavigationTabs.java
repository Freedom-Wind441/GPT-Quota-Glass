package com.shwan.quotaglass;

/** Main tabs share one order; saved identities survive insertion before Settings. */
final class NavigationTabs {

    static final int QUOTA = 0, RECORDS = 1, ANALYSIS = 2, SETTINGS = 3, COUNT = 4;

    static final String[] TITLES = {"额度", "记录", "分析", "设置"};

    private static final String[] KEYS = {"quota", "records", "analysis", "settings"};

    static String key(int tab) {
        return KEYS[Math.max(0, Math.min(COUNT - 1, tab))];
    }

    static int restore(String key, int legacy) {
        if (key != null) {
            for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(key)) return i;
            return QUOTA;
        }
        return legacy == 2 ? SETTINGS : legacy == 1 ? RECORDS : QUOTA;
    }
}
