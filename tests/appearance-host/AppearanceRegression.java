package com.shwan.quotaglass;

import android.content.*;
import java.util.*;

/** Actual policy, preference and execution state with isolated historical key samples. */
public final class AppearanceRegression {
    static int checks;
    static void check(boolean value, String why) {
        checks++;
        if (!value) throw new AssertionError(why);
    }
    static void equalSaved(SharedPreferences prefs, Map<String, ?> expected, String why) {
        check(prefs.getAll().equals(expected), why);
    }

    public static void main(String[] args) {
        for (int api : new int[] {0, 31, 32, 33, 36, 37})
            for (int manual = -1; manual < 4; manual++)
                for (boolean auto : new boolean[] {false, true}) {
                    AppearancePolicy.Config normal = AppearancePolicy.resolve(auto, manual, api, false, false);
                    int desired = auto ? 0 : Math.max(0, Math.min(2, manual));
                    check(normal.material == desired, "fixed visual intention, unknown device not downgraded");
                    check(normal.path == (desired == 0 && api >= 33 ? 2 : 1), "API changes execution path only");
                    check(normal.automatic == auto, "explicit auto distinction");
                    AppearancePolicy.Config lens = AppearancePolicy.resolve(auto, manual, api, true, false);
                    check(lens.material == desired && lens.path == 1, "lens failure preserves style and blur");
                    AppearancePolicy.Config sample = AppearancePolicy.resolve(auto, manual, api, false, true);
                    check(sample.material == desired && sample.path == 0, "sample failure clear path preserves intention");
                }
        SharedPreferences fresh = new SharedPreferences();
        AppearancePreferences.initialize(fresh);
        check(AppearancePreferences.choice(fresh) == 0, "empty installation automatic");
        Map<String, ?> saved = fresh.getAll();
        AppearancePreferences.initialize(fresh);
        equalSaved(fresh, saved, "repeated migration idempotent");
        for (int material = 0; material < 3; material++) {
            SharedPreferences old = new SharedPreferences();
            old.edit().putInt("material", material).putInt("theme_mode", 2)
                    .putInt("theme_seed", 0xff123456).putBoolean("onboarding_v20", true)
                    .putFloat("v1", 65).putLong("t1", 1700000000000L)
                    .putString("history_account", "isolated-fixture").putInt("interval", 15).apply();
            Map<String, ?> before = old.getAll();
            AppearancePreferences.initialize(old);
            check(!AppearancePreferences.automatic(old), "old explicit material stays manual");
            check(AppearancePreferences.choice(old) == material + 1, "legacy enum identity");
            for (String key : before.keySet()) check(before.get(key).equals(old.getAll().get(key)), "historical keys protected");
            AppearancePreferences.choose(old, 0);
            check(old.getInt("material", -1) == material, "auto preserves last manual value");
            old.edit().putInt("theme_seed", 0xffabcdef).apply();
            check(AppearancePreferences.automatic(old), "color never disables material auto");
            AppearancePreferences.choose(old, material + 1);
            check(!AppearancePreferences.automatic(old) && old.getInt("theme_mode", -1) == 2, "manual changes only material item");
        }
        for (String historical : new String[] {"onboarding_v20", "setup", "theme_seed", "v1", "interval"}) {
            SharedPreferences old = new SharedPreferences(); old.edit().putInt(historical, 1).apply();
            AppearancePreferences.initialize(old);
            check(AppearancePreferences.choice(old) == 1, "missing material on existing install keeps legacy liquid default");
        }
        for (int m = 0; m < 3; m++) {
            SharedPreferences target = new SharedPreferences(); AppearancePreferences.initialize(target);
            Map<String, Object> input = new HashMap<>(); input.put("material", m);
            Map<String, Object> validated = BackupConfig.validate(input);
            SharedPreferences.Editor editor = target.edit(); AppearancePreferences.restored(validated, editor);
            editor.putInt("material", m).apply();
            check(AppearancePreferences.choice(target) == m + 1, "old backup imported over auto install disables only old auto intent");
        }
        SharedPreferences target = new SharedPreferences(); target.edit().putInt("material", 2).apply();
        SharedPreferences.Editor e = target.edit(); AppearancePreferences.restored(Collections.emptyMap(), e); e.apply();
        check(AppearancePreferences.choice(target) == 1, "missing historical material restores exact legacy default");
        Map<String, Object> modern = new HashMap<>(); modern.put("material_auto", true); modern.put("appearance_schema", 1); modern.put("material", 2);
        Map<String, Object> valid = BackupConfig.validate(modern);
        e = target.edit(); AppearancePreferences.restored(valid, e);
        e.putBoolean("material_auto", true).putInt("appearance_schema", 1).putInt("material", 2).apply();
        check(AppearancePreferences.choice(target) == 0 && target.getInt("material", 0) == 2, "new backup preserves auto and last manual");
        target.edit().putString("material", "invalid").putString("material_auto", "invalid").putString("appearance_schema", "invalid").apply();
        AppearancePreferences.initialize(target);
        check(AppearancePreferences.choice(target) == 1 && target.getInt("appearance_schema", 0) == 1, "damaged types bounded read without clearing user data");
        target.edit().putInt("material", 9).apply();check(AppearancePreferences.choice(target) == 3, "out-of-range material bounded");

        for (int api : new int[] {31, 36}) {
            android.os.Build.VERSION.SDK_INT = api;
            SharedPreferences prefs = new SharedPreferences(); AppearancePreferences.initialize(prefs);
            int[] callbacks = {0}; AppearanceState state = new AppearanceState(prefs, () -> callbacks[0]++);
            Map<String, ?> before = prefs.getAll();
            int epoch = state.epoch; state.failed(epoch, false);
            check(state.config.path == 1 && state.degraded() && callbacks[0] == 1, "single window lens failure");
            state.failed(epoch, true);
            check(state.config.path == 1 && callbacks[0] == 1, "stale sampling failure ignored");
            state.failed(state.epoch, false);check(callbacks[0] == 1, "repeat failure coalesced");
            equalSaved(prefs, before, "fallback never writes preferences");
            state.failed(state.epoch, true);check(state.config.path == 0 && callbacks[0] == 2, "current sampling failure clear for every consumer");
            AppearanceState.Owner owner = new OwnedContext(state);
            check(AppearanceState.from(new ContextWrapper((Context) owner)) == state, "wrapped window shares one effective state");
            check(AppearanceState.from(new Context()) == null, "application/widget does not borrow window failures");
            epoch = state.epoch; state.refresh(true);
            check(!state.degraded() && state.epoch > epoch && state.config.path == (api >= 33 ? 2 : 1), "foreground recovery uses current intent");
            equalSaved(prefs, before, "recovery never writes prefs");
            epoch = state.epoch;state.refresh(true);check(state.epoch == epoch, "ordinary resume does not allocate new config");
            AppearancePreferences.choose(prefs, 2);state.refresh(false);
            state.failed(epoch, true);check(state.config.material == 1 && state.config.path == 1 && !state.degraded(), "new manual choice defeats old failure");
            int latest = state.epoch;prefs.edit().putInt("theme_seed", 0xff112233).apply();state.refresh(false);
            check(state.epoch == latest && !state.config.automatic, "color edit not material decision");
        }
        System.out.println("PASS appearance policy/migration/window state " + checks + " assertions; framework substitutes, no device-upgrade claim");
    }
    static final class OwnedContext extends Context implements AppearanceState.Owner {
        final AppearanceState state;OwnedContext(AppearanceState state) { this.state = state; }
        public AppearanceState appearanceState() { return state; }
    }
}
