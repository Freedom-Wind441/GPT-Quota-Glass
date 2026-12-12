package com.shwan.quotaglass;

import android.webkit.WebView;

/** Used only in the dedicated :claude process before touching WebView or CookieManager. */
final class ClaudeWebEnvironment {

    private static boolean initialized;

    static synchronized void initialize() {
        if (!initialized) {
            WebView.setDataDirectorySuffix("claude");
            initialized = true;
        }
    }

    private ClaudeWebEnvironment() {}
}
