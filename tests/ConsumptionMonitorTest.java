import com.shwan.quotaglass.core.*;
import java.util.*;

public class ConsumptionMonitorTest {
    static int checks;
    static long now = 2000000000L, reset = now + 18000000L;
    static void check(boolean value, String why) {
        checks++; if (!value) throw new AssertionError(why);
    }
    static QuotaSnapshot.Period p(String id, double value, long at, long cycle) {
        return new QuotaSnapshot.Period(id, OptionalLong.of(18000), OptionalDouble.of(value),
                cycle == 0 ? OptionalLong.empty() : OptionalLong.of(cycle), OptionalLong.of(at),
                QuotaSnapshot.State.KNOWN, QuotaSnapshot.Source.ACCOUNT_API, QuotaSnapshot.Freshness.FRESH);
    }
    static void observe(ConsumptionMonitor.State s, double value) {
        now += 300000L; ConsumptionMonitor.observe(s, Arrays.asList(p("a", value, now, reset)), now);
    }
    public static void main(String[] args) {
        ConsumptionMonitor.State s = new ConsumptionMonitor.State();
        observe(s, .8); check(s.waiting && !s.active, "first sample is baseline, not consumption");
        observe(s, .79); check(s.active && !s.waiting, "credible decline enters active mode");
        List<ConsumptionMonitor.Change> start = ConsumptionMonitor.candidates(s, 5, now);
        check(start.size() == 1 && start.get(0).beginning, "first decline alerts before five-point threshold");
        ConsumptionMonitor.posted(s, start, now);
        check(ConsumptionMonitor.candidates(s, 5, now).isEmpty(), "same event cannot alert again");
        now += 60000; ConsumptionMonitor.observe(s, Arrays.asList(p("a", .73, now, reset)), now);
        check(ConsumptionMonitor.candidates(s, 5, now).isEmpty(), "cooldown holds six-point pending decline");
        now += 240000; ConsumptionMonitor.observe(s, Arrays.asList(p("a", .72, now, reset)), now);
        List<ConsumptionMonitor.Change> cumulative = ConsumptionMonitor.candidates(s, 5, now);
        check(cumulative.size()==1 && Math.abs(cumulative.get(0).decline-7)<1e-8, "cumulative decline survives cooldown");
        ConsumptionMonitor.posted(s, cumulative, now);
        observe(s, .72); observe(s, .72); check(s.active, "two quiet successes do not exit prematurely");
        observe(s, .72); check(!s.active && !s.waiting, "three quiet successes return to regular");
        s = new ConsumptionMonitor.State(); observe(s,.8); observe(s,.7995);
        check(!s.active, "sub-resolution change alone does not trigger");
        observe(s,.799); check(s.active, "small declines accumulate to effective resolution");
        int quiet = s.quiet;
        ConsumptionMonitor.observe(s,Arrays.asList(p("a",.799,now,reset)),now);
        check(s.active && s.quiet == quiet, "duplicate observation does not count as quiet or exit");
        ConsumptionMonitor.failure(s,QuotaSnapshot.Error.NETWORK,now,0);
        check(s.waiting && !s.active && s.retryAt>now, "network failure waits and backs off");
        observe(s,.7); check(s.waiting && !s.active, "recovery establishes baseline rather than claims continuous activity");
        observe(s,.69); check(s.active, "second valid recovery observation can detect decline");
        ConsumptionMonitor.failure(s,QuotaSnapshot.Error.RATE_LIMITED,now,3600000);
        check(s.retryAt>=now+3600000, "Retry-After sets minimum wait");
        ConsumptionMonitor.failure(s,QuotaSnapshot.Error.AUTHENTICATION,now,0);
        check(s.authenticationBlocked, "confirmed authentication failure blocks monitoring");
        observe(s,.68); check(!s.authenticationBlocked, "accepted success clears authentication wait");
        s = new ConsumptionMonitor.State(); observe(s,.8);
        now+=300000; ConsumptionMonitor.observe(s, Arrays.asList(p("a",.6,now,0)),now);
        check(s.waiting && s.windows.isEmpty(), "missing cycle cannot trigger comparison");
        observe(s,.8); now+=300000;
        ConsumptionMonitor.observe(s, Arrays.asList(p("a",.9,now,reset+18000000)),now);
        check(!s.active && s.waiting && ConsumptionMonitor.candidates(s,5,now).isEmpty(), "reset establishes new baseline");
        reset+=18000000;
        observe(s,.95); check(!s.active, "same-cycle increase never counts as negative consumption");
        observe(s,.94); check(s.active, "decline after increase uses new baseline");
        s = new ConsumptionMonitor.State(); now+=300000;
        ConsumptionMonitor.observe(s,Arrays.asList(p("a",.8,now,reset),p("b",.9,now,reset)),now);
        now+=300000; ConsumptionMonitor.observe(s,Arrays.asList(p("a",.7,now,reset),p("b",.88,now,reset)),now);
        List<ConsumptionMonitor.Change> both=ConsumptionMonitor.candidates(s,5,now);
        check(both.size()==2 && Math.abs(both.get(0).decline-10)<1e-8 && Math.abs(both.get(1).decline-2)<1e-8,
                "independent window changes are not added");
        ConsumptionMonitor.expire(s,now+1800001,5);
        check(!s.active && s.waiting, "prolonged missing observations expire active mode");
        System.out.println("PASS ConsumptionMonitor " + checks + " assertions; pure production reducer");
    }
}
