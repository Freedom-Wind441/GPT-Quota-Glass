import java.util.*;
import com.shwan.quotaglass.core.PlatformReading;
import com.shwan.quotaglass.core.QuotaSnapshot.*;
import com.shwan.quotaglass.data.OpenAiUsageParser;

public final class PlatformBoundaryTest {
    private static int count;
    private static void check(boolean b) { count++; if (!b) throw new AssertionError("case " + count); }
    private static void rejected(Runnable f) { boolean rejected=false; try { f.run(); } catch (IllegalArgumentException e) { rejected=true; } check(rejected); }
    private static PlatformReading reading(String platform, PlatformReading.Kind kind, String unit, OptionalDouble value, State state) {
        return new PlatformReading(platform, Optional.empty(), "fixture:window", kind, unit, value,
                OptionalLong.of(18000), OptionalLong.empty(), OptionalLong.of(100), state, Source.ACCOUNT_API, Freshness.FRESH);
    }
    public static void main(String[] args) throws Exception {
        PlatformReading zero=reading("other",PlatformReading.Kind.SUBSCRIPTION_REMAINING_RATIO,"ratio",OptionalDouble.of(0),State.KNOWN);
        check(zero.value.isPresent() && zero.value.getAsDouble()==0);
        PlatformReading unknown=reading("other",PlatformReading.Kind.SUBSCRIPTION_REMAINING_RATIO,"ratio",OptionalDouble.empty(),State.UNKNOWN);
        check(!unknown.value.isPresent());
        PlatformReading money=reading("other",PlatformReading.Kind.MONEY_BALANCE,"USD",OptionalDouble.of(125.4),State.KNOWN);
        PlatformReading tokens=reading("other",PlatformReading.Kind.TOKEN_USAGE,"tokens",OptionalDouble.of(1234),State.KNOWN);
        check(money.kind!=tokens.kind && money.unit.equals("USD") && tokens.unit.equals("tokens"));
        rejected(() -> reading("other",PlatformReading.Kind.SUBSCRIPTION_REMAINING_RATIO,"USD",OptionalDouble.of(.4),State.KNOWN));
        rejected(() -> reading("other",PlatformReading.Kind.MONEY_BALANCE,"ratio",OptionalDouble.of(4),State.KNOWN));
        rejected(() -> reading("other",PlatformReading.Kind.TOKEN_USAGE,"tokens",OptionalDouble.of(-1),State.KNOWN));
        rejected(() -> reading("other",PlatformReading.Kind.SUBSCRIPTION_USED_RATIO,"ratio",OptionalDouble.of(1.1),State.KNOWN));
        rejected(() -> reading("other",PlatformReading.Kind.TOKEN_USAGE,"tokens",OptionalDouble.empty(),State.KNOWN));
        rejected(() -> zero.toQuotaPeriod("openai","openai:codex:"));
        rejected(() -> money.toQuotaPeriod("other","fixture:"));
        PlatformReading used=reading("other",PlatformReading.Kind.SUBSCRIPTION_USED_RATIO,"ratio",OptionalDouble.of(.5),State.KNOWN);
        rejected(() -> used.toQuotaPeriod("other","fixture:"));
        PlatformReading bound=new PlatformReading("other",Optional.of("account-a"),"fixture:window",
                PlatformReading.Kind.SUBSCRIPTION_REMAINING_RATIO,"ratio",OptionalDouble.of(.5),
                OptionalLong.empty(),OptionalLong.empty(),OptionalLong.of(100),State.KNOWN,Source.ACCOUNT_API,Freshness.FRESH);
        rejected(() -> bound.toQuotaPeriod("other","fixture:"));
        rejected(() -> tokens.toQuotaPeriod("other","fixture:"));
        rejected(() -> zero.toQuotaPeriod("other","openai:codex:"));
        check(zero.toQuotaPeriod("other","fixture:").remaining.getAsDouble()==0);
        check(!unknown.toQuotaPeriod("other","fixture:").remaining.isPresent());
        String raw="{\"rate_limit\":{\"primary_window\":{\"used_percent\":25,\"limit_window_seconds\":18000,\"reset_at\":200}}}";
        java.util.List<PlatformReading> readings=OpenAiUsageParser.readings(raw,100);
        check(readings.size()==1 && readings.get(0).platform.equals("openai"));
        check(readings.get(0).kind==PlatformReading.Kind.SUBSCRIPTION_REMAINING_RATIO && readings.get(0).value.getAsDouble()==.75);
        Period p=OpenAiUsageParser.periods(raw,100).get(0);
        check(p.id.equals("openai:codex:primary") && p.remaining.getAsDouble()==.75 && p.resetAtMillis.getAsLong()==200000);
        check(p.durationSeconds.isPresent() && p.durationSeconds.getAsLong()==18000);
        System.out.println("PASS platform boundaries "+count+" checks");
    }
}
