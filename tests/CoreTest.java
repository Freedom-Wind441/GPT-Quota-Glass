import com.shwan.quotaglass.core.*;
import com.shwan.quotaglass.core.QuotaSnapshot.*;
import com.shwan.quotaglass.core.QuotaSnapshot.Error;
import com.shwan.quotaglass.data.LegacyQuotaMapper;
import com.shwan.quotaglass.UsagePayload;
import java.util.*;

public class CoreTest {
    static int checks;

    static void check(boolean value) {
        checks++;
        if (!value)
            throw new AssertionError("case " + checks);
    }

    static void rejects(Runnable block) {
        boolean rejected = false;
        try {
            block.run();
        } catch (IllegalArgumentException e) {
            rejected = true;
        }
        check(rejected);
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-7;
    }

    static QuotaSnapshot map(Map<String, Object> values, boolean connected, long now) {
        return LegacyQuotaMapper.map(values, connected, now);
    }

    public static void main(String[] args) throws Exception {
        for (double p : new double[] {0, 0.1, 26, 74, 99.9, 100}) {
            check(near(QuotaMath.ratio(p), p / 100));
            check(near(QuotaMath.remainingPercent(p), 100 - p));
        }
        for (double bad : new double[] {-1, 100.01, Double.NaN, Double.POSITIVE_INFINITY})
            rejects(() -> QuotaMath.ratio(bad));
        int[] allowed = RefreshPolicy.allowedMinutes();
        allowed[0] = 123;
        check(RefreshPolicy.allowedMinutes()[0] == 5);
        for (int i : new int[] {5, 10, 15, 30, 60, 180, 300})
            check(RefreshPolicy.intervalMinutes(i) == i);
        check(RefreshPolicy.intervalMinutes(6) == 15);
        check(RefreshPolicy.intervalMinutes(-1) == 15);
        check(!RefreshPolicy.stale(1000, 1801000, 15));
        check(RefreshPolicy.stale(1000, 1801001, 15));
        check(RefreshPolicy.ageMillis(2000, 1000) == 0);
        check(RefreshPolicy.staleAfterMillis(Integer.MAX_VALUE) > 0);
        rejects(() -> RefreshPolicy.ageMillis(-1, 100));
        Map<String, Object> v = new HashMap<>();
        QuotaSnapshot s = map(v, false, 10000000);
        check(s.account.authentication == Authentication.UNSIGNED_IN);
        check(s.periods.size() == 4);
        check(s.error == Error.NONE);
        check(!s.fetchedAtMillis.isPresent());
        check(!s.account.id.isPresent());
        for (Period p : s.periods) {
            check(p.state == State.UNKNOWN);
            check(!p.remaining.isPresent());
            check(!p.used().isPresent());
            check(!p.resetAtMillis.isPresent());
        }
        // Real account-shaped JSON -> existing parser -> legacy cache representation -> normalized
        // snapshot.
        String raw =
                "{\"rate_limit\":{\"primary_window\":{\"used_percent\":26,\"limit_window_seconds\":18000,\"reset_at\":2000000000},\"secondary_window\":{\"used_percent\":69,\"limit_window_seconds\":604800}}}";
        for (UsagePayload.Window w : UsagePayload.parse(raw)) {
            v.put("v" + w.scope, (float) w.remaining);
            v.put("d" + w.scope, w.seconds);
            v.put("r" + w.scope, w.reset * 1000L);
            v.put("t" + w.scope, 1000L);
            v.put("s" + w.scope, "账户接口");
        }
        v.put("query_at", 1000L);
        s = map(v, true, 1000);
        check(near(s.periods.get(1).remaining.getAsDouble(), .74));
        check(near(s.periods.get(1).used().getAsDouble(), .26));
        check(near(s.periods.get(2).remaining.getAsDouble(), .31));
        check(s.periods.get(1).resetAtMillis.getAsLong() == 2000000000000L);
        check(!s.periods.get(2).resetAtMillis.isPresent());
        check(s.periods.get(2).durationSeconds.getAsLong() == 604800);
        check(s.fetchedAtMillis.getAsLong() == 1000);
        check(s.account.authentication == Authentication.CONNECTED_UNVERIFIED);
        // A valid token-present boolean alone never asserts current authentication.
        v.put("query_error", "network");
        v.put("query_at", 1001L);
        s = map(v, true, 1002);
        check(s.error == Error.NETWORK);
        check(s.periods.get(1).freshness == Freshness.LAST_KNOWN_AFTER_FAILURE);
        check(near(s.periods.get(1).remaining.getAsDouble(), .74));
        v.put("query_error", "auth");
        check(map(v, true, 1002).account.authentication == Authentication.UNKNOWN);
        check(map(v, false, 1002).account.authentication == Authentication.UNSIGNED_IN);
        String[] codes = {
            "timeout", "blocked", "limited", "server", "payload", "unknown-new", "missing"
        };
        Error[] errors = {
            Error.TIMEOUT,
            Error.ACCESS_BLOCKED,
            Error.RATE_LIMITED,
            Error.SERVER,
            Error.PAYLOAD,
            Error.UNKNOWN,
            Error.AUTHENTICATION
        };
        for (int i = 0; i < codes.length; i++) {
            v.put("query_error", codes[i]);
            check(map(v, true, 1002).error == errors[i]);
        }
        v.remove("query_error");
        check(map(v, true, 1801001).periods.get(1).freshness == Freshness.STALE);
        v.put("v1", 0f);
        check(map(v, true, 1002).periods.get(1).state == State.KNOWN);
        check(map(v, true, 1002).periods.get(1).remaining.getAsDouble() == 0);
        v.remove("v2");
        check(map(v, true, 1002).periods.get(2).state == State.UNKNOWN);
        v.put("v1", Float.NaN);
        check(map(v, true, 1002).periods.get(1).state == State.INVALID);
        check(!map(v, true, 1002).periods.get(1).remaining.isPresent());
        v.put("v1", 100f);
        v.put("s1", "手动记录");
        v.put("s2", "额度页读取");
        s = map(v, true, 1002);
        check(s.periods.get(1).source == Source.MANUAL);
        check(s.periods.get(2).source == Source.VISIBLE_PAGE);
        check(!s.fetchedAtMillis.isPresent());
        // Defensive snapshot lists; new provider/period identifiers need no Android slots.
        Period other =
                new Period(
                        "providerX:daily",
                        OptionalLong.of(86400),
                        OptionalDouble.of(.5),
                        OptionalLong.empty(),
                        OptionalLong.of(1),
                        State.KNOWN,
                        Source.ACCOUNT_API,
                        Freshness.FRESH);
        List<Period> ps = new ArrayList<>();
        ps.add(other);
        s =
                new QuotaSnapshot(
                        new Account(
                                "providerX",
                                Optional.of("fake-account"),
                                Authentication.AUTHENTICATED),
                        ps,
                        OptionalLong.of(1),
                        OptionalLong.of(1),
                        Error.NONE);
        ps.clear();
        check(s.periods.size() == 1);
        boolean immutable = false;
        try {
            s.periods.clear();
        } catch (UnsupportedOperationException e) {
            immutable = true;
        }
        check(immutable);
        rejects(
                () ->
                        new QuotaSnapshot(
                                new Account("x", Optional.empty(), Authentication.UNKNOWN),
                                Arrays.asList(other, other),
                                OptionalLong.empty(),
                                OptionalLong.empty(),
                                Error.NONE));
        rejects(
                () ->
                        new Period(
                                "x",
                                OptionalLong.empty(),
                                OptionalDouble.of(2),
                                OptionalLong.empty(),
                                OptionalLong.empty(),
                                State.KNOWN,
                                Source.UNKNOWN,
                                Freshness.NO_DATA));
        rejects(
                () ->
                        new Period(
                                "x",
                                OptionalLong.empty(),
                                OptionalDouble.of(0),
                                OptionalLong.empty(),
                                OptionalLong.empty(),
                                State.UNKNOWN,
                                Source.UNKNOWN,
                                Freshness.NO_DATA));
        Period unsupported =
                new Period(
                        "x",
                        OptionalLong.empty(),
                        OptionalDouble.empty(),
                        OptionalLong.empty(),
                        OptionalLong.empty(),
                        State.UNSUPPORTED,
                        Source.UNKNOWN,
                        Freshness.NO_DATA);
        check(unsupported.state == State.UNSUPPORTED);
        check(!unsupported.remaining.isPresent());
        System.out.println(
                "PASS " + checks + " Core/model/legacy-bridge checks; no Android classpath");
    }
}
