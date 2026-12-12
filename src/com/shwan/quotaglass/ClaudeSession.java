package com.shwan.quotaglass;

import android.app.Activity;

import com.shwan.quotaglass.core.ClaudeHistoryBatch;
import com.shwan.quotaglass.core.ClaudeHomeState;
import com.shwan.quotaglass.core.ClaudeReading;
import com.shwan.quotaglass.core.ClaudeSessionFence;

final class ClaudeSession implements AndroidPlatformSession {

    private final MainActivity host;

    ClaudeSession(MainActivity host) {
        this.host = host;
    }

    public String id() {
        return "claude";
    }

    public String title() {
        return "Claude";
    }

    public void login() {
        host.openClaude(true);
    }

    public void read() {
        host.openClaude(false);
    }

    public void clear() {
        host.platforms.launchClaude(host.platforms.claudeIntent().putExtra("disconnect", true));
    }

    public void restore() {
        ClaudeSnapshot.restore(host);
    }

    public boolean activityResult(int result, android.content.Intent data) {
        host.platforms.claudePending = false;
        if ((result != Activity.RESULT_OK || data == null)) {
            host.platforms.claudePending = false;
            if (!host.wizard) host.render();
            return true;
        }
        if (result == Activity.RESULT_OK && data != null) {
            if (!ClaudeSessionFence.accepts(
                    data.getLongExtra("request_generation", 0),
                    host.platforms.claudeRequestGeneration)) return true;
            host.platforms.claudePending = false;
            boolean clear = data.getBooleanExtra("clear_reading", false);
            ClaudeReading next = null;
            if (clear) {
                host.platforms.claudeOrgId = null;
                host.platforms.claudeBinding = null;
                host.platforms.claudeHistory = null;
                host.platforms.claudeHistoryError = false;
            } else {
                next =
                        ClaudeReading.create(
                                data.getStringExtra("organization"),
                                data.getDoubleExtra("five", -1),
                                data.getDoubleExtra("week", -1),
                                data.getLongExtra("five_reset", 0),
                                data.getLongExtra("week_reset", 0),
                                data.getLongExtra("observed", 0));
                String binding = data.getStringExtra("session_binding");
                if (next != null && binding != null && binding.matches("[0-9a-f]{64}")) {
                    String id = data.getStringExtra("organization_id");
                    if ((host.platforms.claudeBinding != null
                                    && !host.platforms.claudeBinding.equals(binding))
                            || (host.platforms.claudeOrgId != null
                                    && !host.platforms.claudeOrgId.equals(id))) {
                        host.platforms.claudeHome = host.platforms.claudeHome.clear();
                        host.platforms.claudeHistory = null;
                    }
                    host.platforms.claudeBinding = binding;
                    host.platforms.claudeOrgId =
                            id != null
                                            && id.matches(
                                                    "(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                                    ? id
                                    : null;
                    host.platforms.claudeHistoryError =
                            data.getBooleanExtra("history_error", false);
                    if (data.hasExtra("history_windows")) {
                        ClaudeHistoryBatch batch =
                                ClaudeHistoryBatch.create(
                                        data.getIntArrayExtra("history_windows"),
                                        data.getLongArrayExtra("history_times"),
                                        data.getLongArrayExtra("history_resets"),
                                        data.getDoubleArrayExtra("history_used"));
                        if (batch != null) host.platforms.claudeHistory = batch;
                        else {
                            host.platforms.claudeHistory = null;
                            host.platforms.claudeHistoryError = true;
                        }
                    }
                } else next = null;
            }
            ClaudeHomeState.Error failure =
                    data.hasExtra("query_error")
                            ? ClaudeHomeState.fromWire(data.getStringExtra("query_error"))
                            : ClaudeHomeState.Error.NONE;
            host.platforms.claudeHome = host.platforms.claudeHome.apply(clear, next, failure);
            if (data.getBooleanExtra("history_cleared", false)) {
                host.platforms.claudeHistory =
                        ClaudeHistoryBatch.create(
                                new int[0], new long[0], new long[0], new double[0]);
                host.platforms.claudeHistoryError = false;
            } else if (data.getBooleanExtra("history_invalidated", false)) {
                host.platforms.claudeHistory = null;
                host.platforms.claudeHistoryError = false;
            }
            if (!host.wizard) host.render();
        }
        return true;
    }
}
