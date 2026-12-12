package com.shwan.quotaglass;

import android.webkit.CookieManager;

final class CodexSession implements AndroidPlatformSession {

    private final MainActivity host;

    CodexSession(MainActivity host) {
        this.host = host;
    }

    public String id() {
        return "codex";
    }

    public String title() {
        return "ChatGPT / Codex";
    }

    public void login() {
        host.login();
    }

    public void read() {
        host.query();
    }

    public void clear() {
        ScheduleReceiver.stop(host);
        Vault.clear(host);
        CookieManager.getInstance()
                .removeAllCookies(
                        removed -> {
                            CookieManager.getInstance().flush();
                            WebSessionCleanup.clear(host, null);
                        });
        Surfaces.refresh(host);
    }

    public void restore() {
        host.refreshQuotaPresentation();
    }
}
