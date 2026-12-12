package com.shwan.quotaglass;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Main-process appearance intent is transferred explicitly, never via a cross-process preference
 * cache.
 */
final class UiPreferences implements SharedPreferences {

    private static final String FILE = "ui-preferences-v1.json";

    private static final String[] KEYS = {
        PreferenceKeys.LANGUAGE,
        PreferenceKeys.THEME_MODE,
        PreferenceKeys.FONT_MODE,
        "theme_color_source",
        "theme_seed",
        "theme_custom_seed",
        "material",
        "material_auto",
        "appearance_schema",
        "glass_transparency",
        "motion_mode"
    };

    private static volatile UiPreferences snapshot;

    private final Map<String, Object> values;

    private UiPreferences(JSONObject object) {
        Map<String, Object> map = new HashMap<>();
        for (String key : KEYS) if (object.has(key)) map.put(key, object.opt(key));
        values = Collections.unmodifiableMap(map);
    }

    static SharedPreferences p(Context c) {
        UiPreferences value = snapshot;
        return value == null ? Store.p(c) : value;
    }

    static String fingerprint() {
        return snapshot == null ? "" : snapshot.values.toString();
    }

    static boolean publish(Context c) {
        try {
            JSONObject object = new JSONObject();
            Map<String, ?> all = Store.p(c).getAll();
            for (String key : KEYS) if (all.containsKey(key)) object.put(key, all.get(key));
            SnapshotFile.write(c, FILE, object.toString());
            return true;
        } catch (Exception error) {
            Diagnostics.failure("appearance-publish", error);
            return false;
        }
    }

    static void load(Context c) {
        try {
            String raw = SnapshotFile.read(c, FILE);
            snapshot = new UiPreferences(raw.isEmpty() ? new JSONObject() : new JSONObject(raw));
        } catch (Exception error) {
            Diagnostics.failure("appearance-read", error);
            snapshot = new UiPreferences(new JSONObject());
        }
    }

    public Map<String, ?> getAll() {
        return values;
    }

    public boolean contains(String key) {
        return values.containsKey(key);
    }

    public String getString(String key, String fallback) {
        Object value = values.get(key);
        return value instanceof String ? (String) value : fallback;
    }

    public Set<String> getStringSet(String key, Set<String> fallback) {
        return fallback;
    }

    public int getInt(String key, int fallback) {
        Object value = values.get(key);
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    public long getLong(String key, long fallback) {
        Object value = values.get(key);
        return value instanceof Number ? ((Number) value).longValue() : fallback;
    }

    public float getFloat(String key, float fallback) {
        Object value = values.get(key);
        return value instanceof Number ? ((Number) value).floatValue() : fallback;
    }

    public boolean getBoolean(String key, boolean fallback) {
        Object value = values.get(key);
        return value instanceof Boolean ? (Boolean) value : fallback;
    }

    public Editor edit() {
        throw new UnsupportedOperationException("Immutable process snapshot");
    }

    public void registerOnSharedPreferenceChangeListener(
            OnSharedPreferenceChangeListener listener) {}

    public void unregisterOnSharedPreferenceChangeListener(
            OnSharedPreferenceChangeListener listener) {}
}
