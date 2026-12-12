package com.shwan.quotaglass;

import android.content.SharedPreferences;

import java.util.Map;

/** Persist user intent only. Dynamic capability and failure results never write preferences. */
final class AppearancePreferences {

    static final String AUTO = "material_auto", SCHEMA = "appearance_schema";

    static void initialize(SharedPreferences prefs) {
        try {
            if (prefs.getInt(SCHEMA, 0) >= 1) return;
        } catch (ClassCastException damaged) {
            Diagnostics.failure("AppearancePreferences-fallback", damaged);
            // Repair only the new schema marker; do not clear old user data.
        }
        boolean fresh = prefs.getAll().isEmpty();
        SharedPreferences.Editor edit = prefs.edit().putInt(SCHEMA, 1);
        if (!prefs.contains(AUTO)) edit.putBoolean(AUTO, fresh);
        edit.apply();
    }

    static boolean automatic(SharedPreferences prefs) {
        try {
            return prefs.getBoolean(AUTO, false);
        } catch (ClassCastException damaged) {
            return false;
        }
    }

    static int manual(SharedPreferences prefs) {
        try {
            return AppearancePolicy.manual(prefs.getInt("material", 0));
        } catch (ClassCastException damaged) {
            return 0;
        }
    }

    static int choice(SharedPreferences prefs) {
        return automatic(prefs) ? 0 : manual(prefs) + 1;
    }

    static void choose(SharedPreferences prefs, int choice) {
        SharedPreferences.Editor edit =
                prefs.edit().putInt(SCHEMA, 1).putBoolean(AUTO, choice == 0);
        if (choice > 0) edit.putInt("material", AppearancePolicy.manual(choice - 1));
        edit.apply();
    }

    static void restored(Map<String, Object> values, SharedPreferences.Editor edit) {
        // A legacy backup imported over a new automatic installation keeps its old semantics.
        if (!values.containsKey(AUTO)) edit.putBoolean(AUTO, false);
        if (!values.containsKey(SCHEMA)) edit.putInt(SCHEMA, 1);
        if (!values.containsKey("material")) edit.putInt("material", 0);
    }
}
