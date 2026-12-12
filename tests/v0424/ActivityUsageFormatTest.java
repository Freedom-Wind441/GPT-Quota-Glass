package com.shwan.quotaglass;

public final class ActivityUsageFormatTest {
    private static int checks;
    private static void expect(Double value, boolean count, String expected) {
        checks++;
        String actual = ActivityUsageFormat.value(value, count);
        if (!actual.equals(expected)) throw new AssertionError(value + " -> " + actual + ", expected " + expected);
    }
    public static void main(String[] args) {
        expect(.001, false, "0.001"); expect(.099, false, "0.099"); expect(.1, false, "0.1");
        expect(.000001, false, "0.000001"); expect(.0000001, false, "1E-7");
        expect(0d, false, "0"); expect(null, false, "—");
        expect(Double.NaN, false, "—"); expect(Double.POSITIVE_INFINITY, false, "—");
        expect(-1d, false, "—"); expect(1.23456789, false, "1.23457");
        expect(1234567890d, false, "1.23457E+9");
        for (double count : new double[] {0, 1, 9, 1000001, 1000000000000d}) expect(count, true, java.math.BigDecimal.valueOf(count).toBigIntegerExact().toString());
        expect(null, true, "—"); expect(1.5, true, "—");
        System.out.println("PASS V0.42.4 daily format " + checks + " value/unknown/integer checks");
    }
}
