package com.shwan.quotaglass;

public final class ScrollChromePolicyTest {
    static void check(boolean pass, String name) {
        if (!pass)
            throw new AssertionError(name);
    }

    public static void main(String[] args) {
        for (float height : new float[] {1, 44, 68, 120, 200}) {
            check(ScrollChromePolicy.progress(0, 20, height) == 0, "top");
            check(ScrollChromePolicy.progress(20 + height, 20, height) == 1, "end");
            float before = 0;
            for (int n = 0; n <= 1000; n++) {
                float y = 20 + height * n / 1000f;
                float p = ScrollChromePolicy.progress(y, 20, height);
                check(p >= before && p <= 1, "monotonic");
                check(p - before < .002f, "no threshold jump");
                before = p;
                check(
                        p == ScrollChromePolicy.progress(y, 20, height),
                        "stopped/reversed same position");
            }
        }
        check(ScrollChromePolicy.progress(-40, 0, 60) == 0, "top overscroll");
        System.out.println(
                "PASS continuous position mapping: five font heights, 5005 samples, endpoints/reverse/stop/overscroll.");
    }
}
