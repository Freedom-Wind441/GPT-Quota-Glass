import com.shwan.quotaglass.QuotaParser;
import java.util.*;

public class ParserTest {
    static int count = 0;

    static void check(boolean b) {
        count++;
        if (!b)
            throw new AssertionError("case " + count);
    }

    static List<QuotaParser.Reading> p(String... s) {
        return QuotaParser.parse(Arrays.asList(s));
    }

    public static void main(String[] a) {
        check(p("Hello", "Weekly", "70% remaining").isEmpty());
        check(p("Usage", "5-hour limit", "70% remaining").get(0).remaining == 70);
        check(p("使用情况", "每周额度", "已使用 25％").get(0).remaining == 75);
        check(p("Usage", "Weekly", "100% remaining").get(0).remaining == 100);
        check(p("Usage", "Weekly", "0% remaining").get(0).remaining == 0);
        check(p("Usage", "Weekly", "101% remaining").isEmpty());
        check(p("Usage", "Weekly", "90% used 10% remaining").isEmpty());
        check(p("Usage", "Weekly", "30% used", "50% remaining").isEmpty());
        check(p("Usage", "Weekly", "72.5%", "remaining").get(0).remaining == 72.5);
        check(p("Usage", "Monthly", "73,2% remaining").get(0).remaining == 73.2);
        check(p("Usage", "Weekly", "87%").isEmpty());
        check(p("Usage", "GPT messages", "70% remaining").isEmpty());
        check(p("Usage", "Weekly", "1", "2", "3", "4", "5", "50% remaining").isEmpty());
        check(p("Usage", "5-hour limit", "20% used", "Weekly", "90% remaining").size() == 2);
        check(p("Usage", "Monthly", "NaN% remaining").isEmpty());
        check(p("Usage", "Weekly", "100.1% remaining").isEmpty());
        System.out.println("PASS " + count + " parser boundary cases");
    }
}
