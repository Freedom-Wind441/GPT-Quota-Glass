package com.shwan.quotaglass.data;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.util.ArrayList;
import java.util.OptionalDouble;
import java.util.OptionalLong;

/** Strict parsing of the web usage response. No credential persistence or I/O. */
public final class ClaudeWebParser {

    public static final class Org {

        public final String id, name;

        public final boolean chat;

        private Org(String id, String name, boolean chat) {
            this.id = id;
            this.name = name;
            this.chat = chat;
        }
    }

    public static final class Window {

        public final OptionalDouble used;

        public final OptionalLong resetMillis;

        public final boolean invalid;

        private Window(OptionalDouble used, OptionalLong resetMillis, boolean invalid) {
            this.used = used;
            this.resetMillis = resetMillis;
            this.invalid = invalid;
        }
    }

    public static final class Usage {

        public final Window five, week;

        private Usage(Window five, Window week) {
            this.five = five;
            this.week = week;
        }
    }

    public static Org[] organizations(String raw) throws Exception {
        JSONArray arr = new JSONArray(raw);
        ArrayList<Org> out = new ArrayList<>();
        if (arr.length() > 100) throw new IllegalArgumentException("too many organizations");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("uuid", "");
            if (!id.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))
                continue;
            String name = o.optString("name", "").trim();
            if (name.isEmpty()) name = id;
            if (name.length() > 120) name = name.substring(0, 120);
            boolean chat = false;
            JSONArray caps = o.optJSONArray("capabilities");
            if (caps != null)
                for (int j = 0; j < caps.length(); j++)
                    if ("chat".equalsIgnoreCase(caps.optString(j))) chat = true;
            out.add(new Org(id, name, chat));
        }
        return out.toArray(new Org[0]);
    }

    public static String sessionCookie(String raw) {
        if (raw == null || raw.indexOf('\r') >= 0 || raw.indexOf('\n') >= 0) return null;
        for (String item : raw.split(";")) {
            String t = item.trim();
            if (t.startsWith("sessionKey=")) {
                String value = t.substring(11);
                if (value.length() > 0
                        && value.length() < 4096
                        && value.matches("[A-Za-z0-9._~%+\\-/=]+")) return "sessionKey=" + value;
            }
        }
        return null;
    }

    public static Usage usage(String raw) throws Exception {
        JSONObject o = new JSONObject(raw);
        if (!o.has("five_hour") && !o.has("seven_day"))
            throw new IllegalArgumentException("unrecognized response");
        return new Usage(window(o, "five_hour"), window(o, "seven_day"));
    }

    private static Window window(JSONObject root, String key) {
        Object raw = root.opt(key);
        if (raw == null || raw == JSONObject.NULL)
            return new Window(OptionalDouble.empty(), OptionalLong.empty(), false);
        if (!(raw instanceof JSONObject))
            return new Window(OptionalDouble.empty(), OptionalLong.empty(), true);
        JSONObject o = (JSONObject) raw;
        Object v = o.opt("utilization"), r = o.opt("resets_at");
        OptionalDouble used = OptionalDouble.empty();
        OptionalLong reset = OptionalLong.empty();
        boolean bad = false;
        if (v != null && v != JSONObject.NULL) {
            if (v instanceof Number) {
                double d = ((Number) v).doubleValue();
                if (Double.isFinite(d) && d >= 0 && d <= 100) used = OptionalDouble.of(d);
                else bad = true;
            } else bad = true;
        }
        if (r != null && r != JSONObject.NULL) {
            try {
                if (!(r instanceof String)) throw new IllegalArgumentException();
                long n = Instant.parse((String) r).toEpochMilli();
                if (n <= 0 || n > 4102444800000L) throw new IllegalArgumentException();
                reset = OptionalLong.of(n);
            } catch (Exception e) {
                bad = true;
            }
        }
        return new Window(used, reset, bad);
    }

    private ClaudeWebParser() {}
}
