import com.shwan.quotaglass.WidgetLayoutPolicy;

public class WidgetLayoutPolicyTest {
    private static void check(boolean value, String message) {
        if (!value)
            throw new AssertionError(message);
    }

    public static void main(String[] args) {
        check(
                WidgetLayoutPolicy.WIDTHS.length * WidgetLayoutPolicy.HEIGHTS.length <= 16,
                "RemoteViews variant limit");
        int cases = 0;
        for (int w : new int[] {120, 179, 180, 219, 220, 279, 280, 299, 300, 479, 480, 700})
            for (int h : new int[] {80, 129, 130, 169, 170, 179, 180, 319, 320, 559, 560, 900})
                for (float scale : new float[] {1, 1.3f, 1.5f, 2})
                    for (boolean dual : new boolean[] {false, true}) {
                        WidgetLayoutPolicy p = new WidgetLayoutPolicy(w, h, scale, dual);
                        check(p.tiny != (p.stacked || p.ring), "exclusive layouts");
                        check(!p.details || !p.tiny, "compact omits secondary detail");
                        check(!p.ring || !p.tiny, "no ring in cramped height");
                        cases++;
                    }
        check(new WidgetLayoutPolicy(300, 80, 1, true).tiny, "wide low rows");
        check(new WidgetLayoutPolicy(300, 180, 1, true).ring, "adequate dual rings");
        check(
                new WidgetLayoutPolicy(120, 560, 1, true).ring,
                "narrow tall readable rings retained");
        check(
                !new WidgetLayoutPolicy(120, 560, 2, true).ring
                        && new WidgetLayoutPolicy(120, 560, 2, true).stacked,
                "large-font narrow battery fallback");
        check(
                new WidgetLayoutPolicy(300, 130, 1, true).ring,
                "short but readable circles retained");
        check(
                new WidgetLayoutPolicy(120, 320, 1, true).ring,
                "stack circles before battery fallback");
        check(
                !new WidgetLayoutPolicy(120, 560, 2, true).details,
                "remove secondary info before squeezing fonts");
        check(new WidgetLayoutPolicy(480, 320, 1, true).details, "spacious reset label");
        check(new WidgetLayoutPolicy(220, 560, 1, true).ring, "tall ample dual vertical rings");
        try (java.io.PrintWriter out = new java.io.PrintWriter("build/widget-policy.csv")) {
            out.println("w,h,scale,dual,family,details");
            for (int w = 120; w <= 700; w++)
                for (int h : new int[] {80, 110, 130, 170, 180, 253, 254, 255, 320, 560})
                    for (float sc : new float[] {1, 1.3f, 1.5f, 2})
                        for (boolean d : new boolean[] {false, true}) {
                            WidgetLayoutPolicy p = new WidgetLayoutPolicy(w, h, sc, d);
                            out.println(
                                    w
                                            + ","
                                            + h
                                            + ","
                                            + sc
                                            + ","
                                            + d
                                            + ","
                                            + (p.tiny
                                                    ? "rows"
                                                    : p.stacked
                                                            ? (p.ring ? "stack" : "vertical")
                                                            : "columns")
                                            + ","
                                            + p.details);
                        }
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        System.out.println(
                "PASS "
                        + cases
                        + " arrangement/scale/boundary cases; thresholds and information reduction");
    }
}
