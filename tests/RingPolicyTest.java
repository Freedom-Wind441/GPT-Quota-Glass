package com.shwan.quotaglass;

public class RingPolicyTest {
    static void check(boolean b) {
        if (!b)
            throw new AssertionError();
    }

    public static void main(String[] args) {
        check(RingPolicy.sweep(0) == 0);
        check(RingPolicy.sweep(100) == 360);
        check(RingPolicy.sweep(-1) == 0);
        check(RingPolicy.sweep(120) == 360);
        check(RingPolicy.sweep(50) == 180);
        check(RingPolicy.label(false, 0).equals("—"));
        check(RingPolicy.label(true, 0).equals("0%"));
        check(RingPolicy.label(true, 100).equals("100%"));
        check(RingPolicy.label(true, 88.5f).equals("88.5%"));
        System.out.println("PASS ring boundary and unknown-state semantics");
    }
}
