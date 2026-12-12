import com.shwan.quotaglass.UsagePayload;
import java.util.*;

public class UsagePayloadTest {
    static int count;

    static String window(String used, String duration, String reset) {
        return "{\"used_percent\":"
                + used
                + ",\"limit_window_seconds\":"
                + duration
                + ",\"reset_at\":"
                + reset
                + "}";
    }

    static String payload(String a, String b) {
        return "{\"rate_limit\":{\"primary_window\":" + a + ",\"secondary_window\":" + b + "}}";
    }

    static void check(boolean yes) {
        count++;
        if (!yes)
            throw new AssertionError("case " + count);
    }

    static void reject(String data) throws Exception {
        boolean bad = false;
        try {
            UsagePayload.parse(data);
        } catch (Exception e) {
            bad = true;
        }
        check(bad);
    }

    public static void main(String[] args) throws Exception {
        List<UsagePayload.Window> w =
                UsagePayload.parse(
                        payload(
                                window("42", "18000", "2000000000"),
                                window("84", "604800", "2000000100")));
        check(w.size() == 2);
        check(w.get(0).remaining == 58);
        check(w.get(1).remaining == 16);
        check(w.get(0).reset == 2000000000L);
        check(w.get(1).seconds == 604800);
        check(UsagePayload.parse(payload(window("0", "300", "0"), "null")).get(0).remaining == 100);
        check(
                UsagePayload.parse(payload(window("100", "3600", "null"), "null")).get(0).remaining
                        == 0);
        check(
                UsagePayload.parse(payload(window("25.5", "3600", "0"), "null")).get(0).remaining
                        == 74.5);
        reject("{}");
        reject("{\"rate_limit\":null}");
        reject(payload("null", "null"));
        reject(payload(window("101", "300", "0"), "null"));
        reject(payload(window("-1", "300", "0"), "null"));
        reject(payload(window("null", "300", "0"), "null"));
        reject(payload(window("5", "0", "0"), "null"));
        reject(payload(window("5", "300.5", "0"), "null"));
        reject(payload(window("5", "300", "\"bad\""), "null"));
        reject(payload(window("5", "300", "-1"), "null"));
        reject(payload(window("5", "300", "2000000000.5"), "null"));
        reject(payload(window("5", "300", "0"), window("105", "604800", "0")));
        reject("<html>login</html>");
        check(UsagePayload.parse(payload("null", window("50", "604800", "0"))).get(0).scope == 2);
        System.out.println("PASS " + count + " account payload cases");
    }
}
