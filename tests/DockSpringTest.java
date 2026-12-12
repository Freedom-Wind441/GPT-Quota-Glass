package com.shwan.quotaglass;

public final class DockSpringTest {
    static int checks;

    static void check(boolean ok, String s) {
        checks++;
        if (!ok)
            throw new AssertionError(s);
    }

    static void close(float a, float b, String s) {
        check(Math.abs(a - b) < .00003f, s);
    }

    public static void main(String[] args) {
        float min = 1, rebound = 0;
        for (int hz : new int[] {30, 60, 90, 120, 144}) {
            DockSpring spring = new DockSpring();
            spring.snap(1);
            spring.target(false);
            boolean crossed = false;
            for (int i = 0; i < hz * 2; i++) {
                spring.step(1f / hz);
                check(
                        Float.isFinite(spring.value) && Float.isFinite(spring.velocity),
                        "finite spring");
                check(spring.optical() >= 0 && spring.optical() <= 1, "bounded optical progress");
                check(spring.scale() >= -.18f && spring.scale() <= 1.12f, "bounded visual scale");
                min = Math.min(min, spring.value);
                if (spring.value < 0)
                    crossed = true;
                if (crossed && spring.value > 0)
                    rebound = Math.max(rebound, spring.value);
            }
            check(crossed, "release must undershoot, not monotonic easing");
            check(spring.settled(), "release settles within two seconds");
        }
        // Closed-form stepping is independent of frame subdivision.
        DockSpring whole = new DockSpring(), split = new DockSpring();
        whole.snap(1);
        split.snap(1);
        whole.target(false);
        split.target(false);
        whole.step(.24f);
        for (int i = 0; i < 24; i++) split.step(.01f);
        close(whole.value, split.value, "frame subdivision position");
        close(whole.velocity, split.velocity, "frame subdivision velocity");
        for (float hold : new float[] {.016f, .04f, .08f, .12f, .3f, 1f}) {
            DockSpring spring = new DockSpring();
            spring.target(true);
            spring.step(hold);
            float v = spring.value, velocity = spring.velocity;
            spring.target(false);
            close(v, spring.value, "release position continuity");
            close(velocity, spring.velocity, "release velocity continuity");
            spring.step(.1f);
            v = spring.value;
            velocity = spring.velocity;
            spring.target(true);
            close(v, spring.value, "repress position continuity");
            close(velocity, spring.velocity, "repress velocity continuity");
            spring.step(2);
            check(spring.settled(), "repress settles");
            spring.snap(0);
            check(
                    spring.value == 0 && spring.velocity == 0 && spring.target == 0,
                    "hard reset clears retained energy");
        }
        DockSpring down = new DockSpring();
        down.target(true);
        down.step(.12f);
        check(down.value > .8f && down.value < 1, "press fast but continuous");
        check(min < -.10 && min > -.12, "controlled first undershoot");
        check(rebound > .01 && rebound < .013, "small diminishing rebound");
        System.out.println(
                "PASS DockSpring: "
                        + checks
                        + " assertions; normalized release minimum="
                        + min
                        + "; about "
                        + (-min * (78f / 56f - 1) * 100)
                        + "% size undershoot; fps/interrupt/reset covered");
    }
}
