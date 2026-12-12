package com.shwan.quotaglass;

import java.util.*;

public final class BackupConfigTest {
    static int count;

    static void reject(String key, Object value) {
        Map<String, Object> m = new HashMap<>();
        m.put(key, value);
        try {
            BackupConfig.validate(m);
            throw new AssertionError(key);
        } catch (IllegalArgumentException expected) {
            count++;
        }
    }

    public static void main(String[] args) {
        for (String k : BackupConfig.FLAGS) {
            Map<String, Object> m = new HashMap<>();
            m.put(k, true);
            if (!BackupConfig.validate(m).get(k).equals(true))
                throw new AssertionError();
            count++;
            reject(k, 1);
        }
        for (Map.Entry<String, Integer> e : BackupConfig.MAX.entrySet()) {
            String k = e.getKey();
            Map<String, Object> m = new HashMap<>();
            m.put(k, k.equals("consumption_threshold") ? 1 : 0);
            BackupConfig.validate(m);
            m.put(k, e.getValue());
            BackupConfig.validate(m);
            count += 2;
            reject(k, true);
            reject(k, -1);
            reject(k, e.getValue() + 1);
            reject(k, 0.5);
        }
        for (int m : com.shwan.quotaglass.core.RefreshPolicy.allowedMinutes()) {
            Map<String, Object> v = new HashMap<>();
            for(String key:new String[]{"interval","adaptive_interval","consumption_interval","periodic_interval"}){v.put(key,m);BackupConfig.validate(v);count++;}
        }
        for(String key:new String[]{"interval","adaptive_interval","consumption_interval","periodic_interval"})reject(key,6);
        reject("theme_seed", Long.MAX_VALUE);
        reject("theme_seed", Double.NaN);
        Map<String, Object> m = new HashMap<>();
        m.put("theme_seed", 0xff007aff);
        m.put("session", "malicious");
        m.put("v1", 100);
        m.put("unknown_mode", 1);
        m.put("history_account_key", "local-owner");
        m.put("codex_owner_salt", "local-salt");
        m.put("codex_owner_v1_deadbeef", "local-owner");
        Map<String, Object> v = BackupConfig.validate(m);
        if (v.size() != 1)
            throw new AssertionError();
        count++;
        System.out.println("PASS BackupConfig contract " + count + " checks (no Android SDK)");
    }
}
