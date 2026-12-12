package com.shwan.quotaglass;

import android.content.Context;

import com.shwan.quotaglass.core.ClaudeReading;

import org.json.JSONObject;

final class ClaudeSnapshot {

    private static final String FILE = "claude-current-v1.json";

    static void save(Context context, String organizationId, ClaudeReading reading) {
        try {
            SnapshotFile.write(
                    context,
                    FILE,
                    new JSONObject()
                            .put("organization_id", organizationId)
                            .put("organization", reading.organization)
                            .put("five", reading.fiveUsed)
                            .put("week", reading.weekUsed)
                            .put("five_reset", reading.fiveReset)
                            .put("week_reset", reading.weekReset)
                            .put("observed", reading.observedAt)
                            .toString());
        } catch (Exception failure) {
            Diagnostics.failure("claude-snapshot-write", failure);
        }
    }

    static void clear(Context context) {
        try {
            SnapshotFile.write(context, FILE, "");
        } catch (Exception failure) {
            Diagnostics.failure("claude-snapshot-clear", failure);
        }
    }

    static void restore(MainActivity host) {
        if (host.platforms.claudePending || host.platforms.claudeHome.reading != null) return;
        try {
            String raw = SnapshotFile.read(host, FILE);
            if (raw.isEmpty()) return;
            JSONObject object = new JSONObject(raw);
            ClaudeReading reading =
                    ClaudeReading.create(
                            object.optString("organization"),
                            object.optDouble("five", -1),
                            object.optDouble("week", -1),
                            object.optLong("five_reset", 0),
                            object.optLong("week_reset", 0),
                            object.optLong("observed", 0));
            String id = object.optString("organization_id");
            if (reading != null
                    && id.matches(
                            "(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
                host.platforms.claudeHome =
                        host.platforms.claudeHome.apply(
                                false,
                                reading,
                                com.shwan.quotaglass.core.ClaudeHomeState.Error.NONE);
                host.platforms.claudeOrgId = id;
            }
        } catch (Exception failure) {
            Diagnostics.failure("claude-snapshot-read", failure);
        }
    }

    private ClaudeSnapshot() {}
}
