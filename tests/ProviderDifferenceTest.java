import java.util.*;
import com.shwan.quotaglass.data.OpenAiUsageParser;

/** Old production parser is frozen as a fixture, no networking or shadow side effects. */
public final class ProviderDifferenceTest {
    static int count;

    static String w(String u, String d, String r) {
        return "{\"used_percent\":"
                + u
                + ",\"limit_window_seconds\":"
                + d
                + ",\"reset_at\":"
                + r
                + "}";
    }

    static void compare(String raw) throws Exception {
        List<LegacyUsagePayload.Window> old = null;
        List<OpenAiUsageParser.Window> now = null;
        try {
            old = LegacyUsagePayload.parse(raw);
        } catch (Exception e) {
        }
        try {
            now = OpenAiUsageParser.parse(raw);
        } catch (Exception e) {
        }
        if ((old == null) != (now == null))
            throw new AssertionError("acceptance changed: " + raw);
        if (old != null) {
            if (old.size() != now.size())
                throw new AssertionError();
            for (int i = 0; i < old.size(); i++) {
                LegacyUsagePayload.Window a = old.get(i);
                OpenAiUsageParser.Window b = now.get(i);
                if (a.scope != b.scope
                        || a.remaining != b.remaining
                        || a.reset != b.reset
                        || a.seconds != b.seconds) throw new AssertionError();
            }
        }
        count++;
    }

    public static void main(String[] args) throws Exception {
        String[] windows = {
            "null",
            "{}",
            "4",
            w("0", "18000", "null"),
            w("100", "604800", "0"),
            w("25.5", "7200", "2000000000"),
            w("101", "18000", "0"),
            w("-1", "18000", "0"),
            w("\"25\"", "18000", "0"),
            w("25", "\"18000\"", "0"),
            w("null", "18000", "0"),
            w("5", "300.5", "0"),
            w("5", "0", "0"),
            w("5", "31536001", "0"),
            w("5", "300", "-1"),
            w("5", "300", "4102444801"),
            w("5", "300", "\"bad\"")
        };
        for (String a : windows)
            for (String b : windows)
                compare(
                        "{\"rate_limit\":{\"primary_window\":"
                                + a
                                + ",\"secondary_window\":"
                                + b
                                + "}}");
        for (String raw :
                new String[] {
                    "{}", "[]", "<html>login</html>", "{\"rate_limit\":null}", "{\"rate_limit\":4}"
                }) compare(raw);
        System.out.println(
                "PASS old/new production Provider differential: "
                        + count
                        + " fixtures; acceptance/slots/percent/reset/duration identical");
    }
}
