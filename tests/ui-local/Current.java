import java.util.*;

class Current {
    int selected = 1;
    float position = 1;
    ValueAnimator selection;
    Material material = new Material();

    void refreshLabels() {}

    static class Material {
        void invalidate() {}
    }

    static class PathInterpolator {
        PathInterpolator(float a, float b, float c, float d) {}
    }

    static class InteractionMotion {
        static boolean enabled() {
            return true;
        }

        static final long PAGE = 260;
    }

    static class ValueAnimator {
        static List<ValueAnimator> active = new ArrayList<>();
        float from, to, value;
        boolean canceled;
        java.util.function.Consumer<ValueAnimator> update;

        static ValueAnimator ofFloat(float a, float b) {
            ValueAnimator v = new ValueAnimator();
            v.from = a;
            v.to = b;
            return v;
        }

        void setDuration(long n) {}

        void setInterpolator(PathInterpolator p) {}

        void addUpdateListener(java.util.function.Consumer<ValueAnimator> c) {
            update = c;
        }

        Object getAnimatedValue() {
            return value;
        }

        void start() {
            active.add(this);
            value = from;
            update.accept(this);
        }

        void cancel() {
            canceled = true;
            active.remove(this);
        }

        static void step(float f) {
            for (ValueAnimator v : new ArrayList<>(active)) {
                v.value = v.from + (v.to - v.from) * f;
                v.update.accept(v);
                if (f == 1)
                    active.remove(v);
            }
        }
    }

    private void animateSelection(float from, float to) {
        if (selection != null) {
            selection.cancel();
            selection = null;
        }
        if (from == to || !InteractionMotion.enabled()) {
            position = to;
            material.invalidate();
            return;
        }
        selection = ValueAnimator.ofFloat(from, to);
        selection.setDuration(InteractionMotion.PAGE);
        selection.setInterpolator(new PathInterpolator(.18f, .86f, .25f, 1f));
        selection.addUpdateListener(
                a -> {
                    position = (Float) a.getAnimatedValue();
                    material.invalidate();
                });
        selection.start();
    }

    void preview(float index) {
        if (selection != null)
            selection.cancel();
        position = Math.max(0, Math.min(3, index));
        material.invalidate();
    }

    void select(int index) {
        selected = index;
        refreshLabels();
        animateSelection(position, index);
    }

    static int checks;

    static void check(boolean b) {
        checks++;
        if (!b)
            throw new AssertionError("selection mismatch");
    }

    public static void main(String[] args) {
        Current d = new Current();
        d.preview(3);
        d.select(1);
        d.select(3);
        ValueAnimator.step(1);
        check(d.selected == 3 && d.position == 3);
        Random random = new Random(38);
        for (int i = 0; i < 2000; i++) {
            int n = random.nextInt(4);
            d.select(n);
            ValueAnimator.step(random.nextFloat());
            if (i % 3 == 0)
                d.preview(random.nextFloat() * 3);
            d.select(n);
            ValueAnimator.step(1);
            check(d.selected == n && Math.abs(d.position - n) < .0001);
        }
        for (int n = 0; n < 4; n++) {
            d.select(n);
            ValueAnimator.step(1);
            d.preview(2.5f);
            d.select(n);
            ValueAnimator.step(1);
            check(d.selected == n && d.position == n);
        }
        System.out.println(
                "PASS "
                        + checks
                        + " extracted production animation-method scenarios (scheduler spy, not Android frames)");
    }
}
