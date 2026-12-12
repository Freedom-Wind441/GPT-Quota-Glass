package com.shwan.quotaglass;

import android.content.SharedPreferences;
import java.lang.reflect.*;
import java.util.*;

/** Production color transaction, with Android-like memory update on disk failure. */
public final class ColorEditSessionTest {
    static int checks;

    static void check(boolean v, String message) {
        checks++;
        if (!v)
            throw new AssertionError(message);
    }

    static final class Backend implements InvocationHandler {
        Map<String, Object> data = new HashMap<>();
        int writes;
        boolean fail;
        final SharedPreferences prefs =
                (SharedPreferences)
                        Proxy.newProxyInstance(
                                getClass().getClassLoader(),
                                new Class[] {SharedPreferences.class},
                                this);

        public Object invoke(Object p, Method m, Object[] a) {
            String n = m.getName();
            if (n.equals("contains"))
                return data.containsKey(a[0]);
            if (n.equals("getInt"))
                return data.getOrDefault(a[0], a[1]);
            if (n.equals("edit")) {
                Map<String, Object> changes = new HashMap<>();
                return Proxy.newProxyInstance(
                        getClass().getClassLoader(),
                        new Class[] {SharedPreferences.Editor.class},
                        (e, method, args) -> {
                            String key = method.getName();
                            if (key.equals("putInt")) {
                                changes.put((String) args[0], args[1]);
                                return e;
                            }
                            if (key.equals("remove")) {
                                changes.put((String) args[0], null);
                                return e;
                            }
                            if (key.equals("commit")) {
                                writes++;
                                for (String k : changes.keySet()) {
                                    if (changes.get(k) == null)
                                        data.remove(k);
                                    else data.put(k, changes.get(k));
                                }
                                boolean ok = !fail;
                                fail = false;
                                return ok;
                            }
                            throw new AssertionError(key);
                        });
            }
            throw new AssertionError(n);
        }
    }

    public static void main(String[] args) {
        for (boolean existing : new boolean[] {false, true}) {
            Backend b = new Backend();
            if (existing)
                b.data.put("theme_seed", 0xff2678d6);
            b.data.put("material", 2);
            b.data.put("low_latched_1", true);
            b.data.put("v1", 25f);
            Map<String, Object> original = new HashMap<>(b.data);
            ColorEditSession cancel = new ColorEditSession(b.prefs);
            for (int i = 0; i < 1000; i++) cancel.selected = 0xff000000 | i;
            check(b.writes == 0 && original.equals(b.data), "drag and cancel never write");
            ColorEditSession done = new ColorEditSession(b.prefs);
            done.selected = 0xff8758d1;
            check(done.save(), "complete succeeds");
            check(b.writes == 1, "complete writes once");
            check(
                    new ColorEditSession(b.prefs).selected == done.selected,
                    "fresh session loads saved color");
            check(
                    b.data.get("material").equals(2)
                            && b.data.get("low_latched_1").equals(true)
                            && b.data.get("v1").equals(25f),
                    "unrelated configuration and quota preserved");
            ColorEditSession stale = new ColorEditSession(b.prefs);
            b.data.put("theme_seed", 0xffdf634c);
            stale.selected = 0xff123456;
            int count = b.writes;
            check(
                    !stale.save()
                            && b.writes == count
                            && b.data.get("theme_seed").equals(0xffdf634c),
                    "stale completion does not replace newer commit");
            b.data.clear();
            b.data.putAll(original);
            ColorEditSession failed = new ColorEditSession(b.prefs);
            failed.selected = 0xffc64380;
            b.fail = true;
            check(!failed.save(), "disk failure is observable");
            check(b.data.equals(original), "memory restored without resetting other keys");
            check(failed.save(), "same session retries");
            check(b.data.get("theme_seed").equals(failed.selected), "retry persists desired value");
        }
        Backend b = new Backend();
        ColorEditSession edit = new ColorEditSession(b.prefs);
        b.data.put("theme_seed", 0xff007aff);
        check(!edit.save(), "new explicit default invalidates an older absent-default panel");
        System.out.println("ColorEditSession PASS " + checks + " assertions");
    }
}
