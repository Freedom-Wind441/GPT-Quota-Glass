package com.shwan.quotaglass.core;

/** Selection identity and drag-zone transitions, independent from views and credentials. */
public final class PlatformSelection {

    public static final String CODEX = "codex", CLAUDE = "claude", GEMINI = "gemini";

    public static String normalize(String name) {
        return GEMINI.equals(name) ? GEMINI : CLAUDE.equals(name) ? CLAUDE : CODEX;
    }

    public static String forCodexNotification(String selected, boolean codexIntent) {
        return codexIntent ? CODEX : normalize(selected);
    }

    public static final class Drag {

        private int target = -1;

        public int move(float x, float y, float x0, float y0, float x1, float y1, float radius) {
            double a = Math.hypot(x - x0, y - y0), b = Math.hypot(x - x1, y - y1);
            int next = a <= radius && a <= b ? 0 : b <= radius ? 1 : -1;
            int entered = next >= 0 && next != target ? next : -1;
            target = next;
            return entered;
        }

        public int move(
                float x,
                float y,
                float x0,
                float y0,
                float x1,
                float y1,
                float x2,
                float y2,
                float radius) {
            double a = Math.hypot(x - x0, y - y0),
                    b = Math.hypot(x - x1, y - y1),
                    c = Math.hypot(x - x2, y - y2);
            int next =
                    a <= radius && a <= b && a <= c
                            ? 0
                            : b <= radius && b <= c ? 1 : c <= radius ? 2 : -1;
            int entered = next >= 0 && next != target ? next : -1;
            target = next;
            return entered;
        }

        public int release() {
            int result = target;
            target = -1;
            return result;
        }

        public void cancel() {
            target = -1;
        }
    }

    private PlatformSelection() {}
}
