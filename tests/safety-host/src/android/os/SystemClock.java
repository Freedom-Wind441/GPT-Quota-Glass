package android.os;
/** Monotonic host clock adapter, not an Android timing assertion. */
public final class SystemClock {
    public static long elapsedRealtime() { return System.nanoTime() / 1000000L; }
}
