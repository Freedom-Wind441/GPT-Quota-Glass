package com.shwan.quotaglass;

import android.app.Activity;

final class GeminiSession implements AndroidPlatformSession {

    private final MainActivity host;

    GeminiSession(MainActivity host) {
        this.host = host;
    }

    public String id() {
        return "gemini";
    }

    public String title() {
        return "Gemini";
    }

    public void login() {
        host.launchGemini(true, false);
    }

    public void read() {
        host.prefs().edit().putString(PreferenceKeys.ACTIVE_PLATFORM, "gemini").apply();
        host.launchGemini(false, false);
    }

    public void clear() {
        host.platforms.launchGeminiCommand(true);
    }

    public void restore() {
        if (new java.io.File(host.getNoBackupFilesDir(), "gemini-current-v1.json").exists())
            host.platforms.geminiReading = GeminiStore.published(host);
    }

    public boolean activityResult(int result, android.content.Intent data) {
        if (result == Activity.RESULT_OK
                && data != null
                && data.getLongExtra("request_generation", 0)
                        != host.platforms.geminiRequestGeneration) return true;
        host.platforms.geminiPending = false;
        host.platforms.refreshPublished();
        host.platforms.geminiFailure =
                result == Activity.RESULT_OK && data != null
                        ? data.getStringExtra("query_error")
                        : null;
        if (!host.wizard) host.render();
        return true;
    }
}
