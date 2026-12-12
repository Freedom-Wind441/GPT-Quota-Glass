package com.shwan.quotaglass;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.IOException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/** Android backup validation and account transaction; no UI or surface publication. */
final class BackupRestore {

    static void apply(Context c, JSONObject data) throws Exception {
        if (data.getInt("format") != 1)
            throw new IllegalArgumentException("Unsupported backup format");
        JSONObject config = data.getJSONObject("config");
        Map<String, Object> values = new LinkedHashMap<>();
        Iterator<String> keys = config.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            values.put(k, config.get(k));
        }
        Map<String, Object> validated = BackupConfig.validate(values);
        Object rawToken = data.opt("token");
        if (rawToken != null && rawToken != JSONObject.NULL && !(rawToken instanceof String))
            throw new IllegalArgumentException("Invalid backup session");
        String token = rawToken instanceof String ? (String) rawToken : "";
        if (!token.isEmpty() && !com.shwan.quotaglass.data.SessionToken.wellFormed(token))
            throw new IllegalArgumentException("Invalid backup session");
        synchronized (Vault.class) {
            SharedPreferences.Editor e = Store.p(c).edit();
            AppearancePreferences.restored(validated, e);
            if (!validated.containsKey(BackupConfig.COLOR_SOURCE))
                e.putInt(BackupConfig.COLOR_SOURCE, 0);
            if (!validated.containsKey(BackupConfig.CUSTOM_COLOR))
                e.remove(BackupConfig.CUSTOM_COLOR);
            if (!validated.containsKey(BackupConfig.MOTION)) e.putInt(BackupConfig.MOTION, 0);
            for (Map.Entry<String, Object> item : validated.entrySet())
                if (item.getValue() instanceof Boolean)
                    e.putBoolean(item.getKey(), (Boolean) item.getValue());
                else e.putInt(item.getKey(), (Integer) item.getValue());
            // Encryption can fail; no preferences have been committed at this point.
            if (!token.isEmpty()) Vault.stageSession(c, token, e);
            boolean saved = e.commit();
            if (!token.isEmpty()) {
                QueryState.changed(c);
                QuotaHistoryStore.accountChanged(c);
            }
            if (!saved) throw new IOException("Unable to save preferences");
            if (token.isEmpty()
                    && (validated.containsKey(MonitorRuntime.PERIODIC)
                            || validated.containsKey(MonitorRuntime.PERIODIC_INTERVAL)))
                MonitorRuntime.periodicChanged(c);
        }
    }
}
