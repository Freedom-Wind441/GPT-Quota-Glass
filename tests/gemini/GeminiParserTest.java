package com.shwan.quotaglass;
import com.shwan.quotaglass.core.GeminiReading;
import com.shwan.quotaglass.data.GeminiWebParser;
import org.json.*;

public final class GeminiParserTest {
    private static int checks;
    private static void check(boolean value, String why) {
        checks++;
        if (!value) throw new AssertionError(why);
    }
    private static JSONObject payload() throws Exception {
        return new JSONObject("{\"requestId\":\"req-1\",\"kind\":\"success\",\"account\":\"person@example.test\",\"tier\":\"TIER1\",\"pools\":["
            + "{\"poolType\":\"GXU_FIVE_HOURLY\",\"percentageUsed\":0.24,\"windowRefreshesAt\":\"2026-10-15T05:43:53.558200Z\"},"
            + "{\"poolType\":\"GXU_WEEKLY\",\"percentageUsed\":0.01786011}]}");
    }
    public static void main(String[] args) throws Exception {
        JSONObject p = payload();
        GeminiReading r = GeminiWebParser.parse(p.toString(), "req-1", 12345);
        check(r.fiveUsed == 24, "fraction becomes percent exactly once");
        check(Math.abs(r.weekUsed - 1.786011) < 0.000001, "small fraction preserves precision");
        check(r.fiveReset > 0 && r.weekReset == 0, "missing reset remains unknown");
        check(r.observedAt == 12345, "native observation time");
        p.getJSONArray("pools").getJSONObject(0).put("resetLabel", "15:15").remove("windowRefreshesAt");
        r = GeminiWebParser.parse(p.toString(), "req-1", 12345);
        check(r.fiveReset == 0 && r.fiveResetLabel.equals("15:15"), "visible time label is not guessed into a date or time zone");
        check(GeminiWebParser.restore(GeminiWebParser.save(r)).fiveResetLabel.equals("15:15"), "visible reset label persists");
        check(r.account.equals("person@example.test"), "account bound");
        p.getJSONArray("pools").getJSONObject(0).put("percentageUsed", 0);
        r = GeminiWebParser.parse(p.toString(), "req-1", 12345);
        check(r.fiveUsed == 0, "true zero preserved");
        p.getJSONArray("pools").getJSONObject(0).put("percentageUsed", JSONObject.NULL);
        r = GeminiWebParser.parse(p.toString(), "req-1", 12345);
        check(r.fiveUsed == null && r.weekUsed != null, "missing is independent of known window");
        check(GeminiWebParser.restore(GeminiWebParser.save(r)).account.equals(r.account), "cache round trip");
        check(!r.accountKey().equals(GeminiWebParser.parse(payload().put("account", "other@example.test").toString(), "req-1", 1).accountKey()), "account cache partition");
        for (String bad : new String[]{"late-request", ""}) {
            try { GeminiWebParser.parse(payload().toString(), bad, 1); throw new AssertionError("accepted stale response"); }
            catch (GeminiWebParser.Failure expected) { check(expected.kind.equals("stale"), "request fence"); }
        }
        for (String bad : new String[]{"", "line\nbreak@example.test", "not-an-email"}) {
            try { GeminiWebParser.parse(payload().put("account", bad).toString(), "req-1", 1); throw new AssertionError("accepted unknown account"); }
            catch (GeminiWebParser.Failure expected) { check(expected.kind.equals("identity"), "identity must be known"); }
        }
        p = payload();
        p.getJSONArray("pools").put(p.getJSONArray("pools").getJSONObject(0));
        try { GeminiWebParser.parse(p.toString(), "req-1", 1); throw new AssertionError("accepted ambiguous windows"); }
        catch (GeminiWebParser.Failure expected) { check(expected.kind.equals("payload"), "duplicate window rejected"); }
        for (String kind : new String[]{"auth","network","limited","payload","identity","account_changed","unsupported"}) {
            try { GeminiWebParser.parse(new JSONObject().put("requestId","req-1").put("kind",kind).toString(),"req-1",1); throw new AssertionError("accepted failure"); }
            catch (GeminiWebParser.Failure expected) { check(expected.kind.equals(kind), "typed failure retained"); }
        }
        System.out.println("PASS Gemini parser " + checks + " mapping, identity, stale response and error checks");
    }
}
