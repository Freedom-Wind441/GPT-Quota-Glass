package com.shwan.quotaglass;

import android.content.Intent;

import com.shwan.quotaglass.core.ClaudeHistoryBatch;
import com.shwan.quotaglass.core.ClaudeHomeState;
import com.shwan.quotaglass.core.GeminiQuota;
import com.shwan.quotaglass.core.GeminiReading;
import com.shwan.quotaglass.repository.QuotaRepository;

import java.util.List;

final class PlatformController {

    private final MainActivity activityHost;

    PlatformController(MainActivity activityHost) {
        this.activityHost = activityHost;
    }

    ClaudeHomeState claudeHome = ClaudeHomeState.empty();

    ClaudeHistoryBatch claudeHistory;

    boolean claudeHistoryError;

    String claudeOrgId;

    String claudeBinding;

    byte[] claudeSalt = new byte[32];

    long claudeRequestGeneration;

    boolean claudePending;

    static final int CLAUDE_REQUEST = RequestCodes.CLAUDE;

    static final int GEMINI_REQUEST = RequestCodes.GEMINI;

    long geminiRequestGeneration;

    boolean geminiPending;

    GeminiReading geminiReading;

    String geminiFailure;
    private long geminiClock = System.currentTimeMillis();

    int geminiRecordLimit = 30;

    PlatformRegistry.Definition definition() {
        return PlatformRegistry.definition(
                activityHost.prefs().getString(PreferenceKeys.ACTIVE_PLATFORM, "codex"));
    }

    boolean openSurface(Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (!GeminiSurfaces.HOME.equals(action) && !GeminiSurfaces.RECORDS.equals(action))
            return false;
        if (!activityHost.wizard) {
            activityHost.prefs().edit().putString(PreferenceKeys.ACTIVE_PLATFORM, "gemini").apply();
            activityHost.tab =
                    GeminiSurfaces.RECORDS.equals(action)
                            ? NavigationTabs.RECORDS
                            : NavigationTabs.QUOTA;
            activityHost.section = Routes.ROOT;
            activityHost.sectionHistory.clear();
            activityHost.scrollPositions.clear();
            refreshPublished();
            activityHost.planSaved();
            activityHost.publish();
        }
        intent.setAction(null);
        return true;
    }

    boolean refreshPublished() {
        GeminiReading next = GeminiStore.published(activityHost);
        if (next == null && geminiReading == null
                || next != null
                        && geminiReading != null
                        && next.observedAt == geminiReading.observedAt
                        && next.account.equals(geminiReading.account)) return false;
        geminiReading = next;
        geminiFailure = null;
        geminiRecordLimit = 30;
        return true;
    }

    boolean refreshSurfaceClock() {
        if (!isGemini()) return false;
        boolean changed = refreshPublished();
        long now = System.currentTimeMillis();
        if (activityHost.tab == NavigationTabs.QUOTA && geminiReading != null) {
            for (GeminiQuota window : GeminiQuota.values())
                changed |=
                        window.expired(geminiReading, geminiClock)
                                != window.expired(geminiReading, now);
        }
        geminiClock = now;
        return changed
                && (activityHost.tab == NavigationTabs.QUOTA
                        || activityHost.tab == NavigationTabs.RECORDS);
    }

    boolean isGemini() {
        return "gemini".equals(definition().id);
    }

    boolean isCodex() {
        return "codex".equals(definition().id);
    }

    String activePlatformName() {
        return definition().name;
    }

    void launchGeminiCommand(boolean disconnect) {
        if (geminiPending) return;
        if (!UiPreferences.publish(activityHost)) {
            activityHost.toast("操作失败，请重试");
            return;
        }
        geminiPending = true;
        if (++geminiRequestGeneration <= 0) geminiRequestGeneration = 1;
        try {
            activityHost.startActivityForResult(
                    new Intent(activityHost, GeminiWebActivity.class)
                            .putExtra("request_generation", geminiRequestGeneration)
                            .putExtra("disconnect", disconnect),
                    GEMINI_REQUEST);
        } catch (RuntimeException failure) {
            geminiPending = false;
            throw failure;
        }
    }

    void launchGemini(boolean login, boolean history) {
        if (geminiPending) return;
        if (!UiPreferences.publish(activityHost)) {
            activityHost.toast("操作失败，请重试");
            return;
        }
        if (++geminiRequestGeneration <= 0) geminiRequestGeneration = 1;
        geminiPending = true;
        try {
            activityHost.startActivityForResult(
                    new Intent(activityHost, GeminiWebActivity.class)
                            .putExtra("request_generation", geminiRequestGeneration)
                            .putExtra("start_login", login)
                            .putExtra("history", history),
                    GEMINI_REQUEST);
        } catch (RuntimeException failure) {
            geminiPending = false;
            throw failure;
        }
    }

    boolean isClaude() {
        return "claude".equals(definition().id);
    }

    void choosePlatform() {
        List<PlatformRegistry.Definition> items = PlatformRegistry.ALL;
        String active = definition().id;
        String[] names = new String[items.size()];
        int current = 0;
        for (int i = 0; i < items.size(); i++) {
            names[i] = items.get(i).name;
            if (items.get(i).id.equals(active)) current = i;
        }
        final int selected = current;
        SettingsSelector.show(
                activityHost,
                "更换平台",
                names,
                current,
                index -> {
                    if (index == selected) return;
                    activityHost
                            .prefs()
                            .edit()
                            .putString(PreferenceKeys.ACTIVE_PLATFORM, items.get(index).id)
                            .apply();
                    activityHost.tab = NavigationTabs.QUOTA;
                    activityHost.section = Routes.ROOT;
                    activityHost.sectionHistory.clear();
                    activityHost.scrollPositions.clear();
                    activityHost.planSaved();
                    activityHost.publish();
                    activityHost.render();
                });
    }

    void openClaude(boolean login) {
        if (claudePending) return;
        if (login) {
            claudeHome = claudeHome.clear();
            claudeOrgId = null;
            claudeBinding = null;
            claudeHistory = null;
            claudeHistoryError = false;
        }
        Intent i =
                claudeIntent()
                        .putExtra(login ? "start_login" : "auto_refresh", true)
                        .putExtra("return_on_success", true);
        launchClaude(i);
    }

    Intent claudeIntent() {
        if (++claudeRequestGeneration <= 0) claudeRequestGeneration = 1;
        Intent i =
                new Intent(activityHost, ClaudeWebActivity.class)
                        .putExtra("request_generation", claudeRequestGeneration)
                        .putExtra("fence_salt", claudeSalt);
        if (claudeOrgId != null) i.putExtra("organization_id", claudeOrgId);
        if (claudeBinding != null) i.putExtra("previous_binding", claudeBinding);
        return i;
    }

    void manageClaude() {
        if (!claudePending) launchClaude(claudeIntent());
    }

    void launchClaude(Intent intent) {
        if (claudePending) return;
        if (!UiPreferences.publish(activityHost)) {
            activityHost.toast("操作失败，请重试");
            return;
        }
        claudePending = true;
        try {
            activityHost.startActivityForResult(intent, CLAUDE_REQUEST);
        } catch (RuntimeException e) {
            claudePending = false;
            throw e;
        }
    }

    void openGeminiUsage() {
        activityHost.prefs().edit().putString(PreferenceKeys.ACTIVE_PLATFORM, "gemini").apply();
        launchGemini(false, false);
    }

    private final java.util.Map<String, AndroidPlatformSession> sessions =
            new java.util.HashMap<>();

    AndroidPlatformSession session(String id) {
        PlatformRegistry.Definition definition = PlatformRegistry.definition(id);
        AndroidPlatformSession current = sessions.get(definition.id);
        if (current == null) {
            current = definition.factory.apply(activityHost);
            sessions.put(definition.id, current);
        }
        return current;
    }

    boolean result(int request, int result, android.content.Intent data) {
        for (PlatformRegistry.Definition definition : PlatformRegistry.ALL)
            if (definition.requestCode >= 0 && definition.requestCode == request)
                return session(definition.id).activityResult(result, data);
        return false;
    }

    void restoreSessions(android.os.Bundle state) {
        for (PlatformRegistry.Definition definition : PlatformRegistry.ALL)
            session(definition.id)
                    .restoreState(
                            state == null
                                    ? null
                                    : state.getBundle("platform.session." + definition.id));
    }

    void saveSessions(android.os.Bundle state) {
        for (PlatformRegistry.Definition definition : PlatformRegistry.ALL) {
            android.os.Bundle own = new android.os.Bundle();
            session(definition.id).saveState(own);
            state.putBundle("platform.session." + definition.id, own);
        }
    }

    void queryWizard(boolean force) {
        if (activityHost.isFinishing() || activityHost.isDestroyed()) return;
        if (!activityHost.wizard
                || activityHost.step != 0
                || !Vault.connected(activityHost)
                || activityHost.wizardQueryRunning) return;
        String session = activityHost.prefs().getString(PreferenceKeys.SESSION, "");
        if (!force && session.equals(activityHost.wizardQueriedSession)) return;
        activityHost.wizardQueriedSession = session;
        activityHost.wizardQueryRunning = true;
        new Thread(
                        () -> {
                            QuotaRepository.Receipt outcome = null;
                            try {
                                outcome =
                                        QueryClient.query(
                                                activityHost.getApplicationContext(), false);
                            } catch (RuntimeException error) {
                                Diagnostics.failure("wizard-query", error);
                            }
                            final QuotaRepository.Receipt receipt = outcome;
                            activityHost.runOnUiThread(
                                    () -> {
                                        activityHost.wizardQueryRunning = false;
                                        synchronized (Vault.class) {
                                            if (!QueryState.current(activityHost, receipt)) return;
                                        }
                                        Store.frame(activityHost, activityHost::updateWizardQuota);
                                    });
                        },
                        "quota-wizard-once")
                .start();
    }
}
