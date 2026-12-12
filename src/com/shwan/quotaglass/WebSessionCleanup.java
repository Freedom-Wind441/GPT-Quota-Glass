package com.shwan.quotaglass;

import android.content.Context;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewDatabase;

/** Runs in the WebView directory's owning process after cookie deletion. */
final class WebSessionCleanup {

    @SuppressWarnings("deprecation")
    static void clear(Context c, WebView current) {
        WebView view = current == null ? new WebView(c) : current;
        view.stopLoading();
        view.clearCache(true);
        view.clearFormData();
        view.clearHistory();
        WebViewDatabase.getInstance(c).clearFormData();
        WebViewDatabase.getInstance(c).clearHttpAuthUsernamePassword();
        WebStorage.getInstance().deleteAllData();
        if (current == null) view.destroy();
    }

    private WebSessionCleanup() {}
}
