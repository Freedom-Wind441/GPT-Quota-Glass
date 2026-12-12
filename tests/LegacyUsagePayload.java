import org.json.*;
import java.util.*;

/** Parse percentages only with an explicit period. Commit only after complete validation. */
public final class LegacyUsagePayload {
    public static final class Window {
        public final int scope;
        public final double remaining;
        public final long reset, seconds;

        Window(int s, double r, long t, long d) {
            scope = s;
            remaining = r;
            reset = t;
            seconds = d;
        }
    }

    public static List<Window> parse(String raw) throws Exception {
        JSONObject root = new JSONObject(raw);
        JSONObject rate = root.optJSONObject("rate_limit");
        if (rate == null)
            throw new Exception("账号未返回可读取的 Work / Codex 额度");
        List<Window> out = new ArrayList<>();
        String[] keys = {"primary_window", "secondary_window"};
        for (int i = 0; i < 2; i++) {
            JSONObject w = rate.optJSONObject(keys[i]);
            if (w == null)
                continue;
            double used = w.getDouble("used_percent");
            Object d = w.get("limit_window_seconds"), r = w.opt("reset_at");
            if (!(d instanceof Number)
                    || ((Number) d).doubleValue() != ((Number) d).longValue()
                    || (r != null
                            && r != JSONObject.NULL
                            && (!(r instanceof Number)
                                    || ((Number) r).doubleValue() != ((Number) r).longValue())))
                throw new Exception("额度周期或重置时间格式异常");
            long duration = ((Number) d).longValue(),
                    reset = r == null || r == JSONObject.NULL ? 0 : ((Number) r).longValue();
            if (!Double.isFinite(used)
                    || used < 0
                    || used > 100
                    || duration <= 0
                    || duration > 31536000L
                    || reset < 0
                    || reset > 4102444800L) throw new Exception("额度字段异常，保留旧记录");
            out.add(
                    new Window(
                            i + 1,
                            com.shwan.quotaglass.core.QuotaMath.remainingPercent(used),
                            reset,
                            duration));
        }
        if (out.isEmpty())
            throw new Exception("没有可识别的额度周期");
        return out;
    }
}
