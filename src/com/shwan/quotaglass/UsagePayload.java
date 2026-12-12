package com.shwan.quotaglass;

import com.shwan.quotaglass.data.OpenAiUsageParser;

import java.util.ArrayList;
import java.util.List;

/** Legacy facade only. Provider parsing lives in data; callers retain percent/seconds contract. */
public final class UsagePayload {

    public static final class Window {

        public final int scope;

        public final double remaining;

        public final long reset, seconds;

        Window(int s, double r, long t, long d) {
            scope = s;
            remaining = r;
            reset = t;
            seconds = d;
        }
    }

    public static List<Window> parse(String raw) throws Exception {
        List<Window> out = new ArrayList<>();
        for (OpenAiUsageParser.Window w : OpenAiUsageParser.parse(raw))
            out.add(new Window(w.scope, w.remaining, w.reset, w.seconds));
        return out;
    }
}
