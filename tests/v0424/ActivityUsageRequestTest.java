package com.shwan.quotaglass;

import android.content.Context;
import com.shwan.quotaglass.core.ActivityUsage.Metric;
import java.lang.reflect.Field;
import java.time.*;
import java.util.concurrent.*;

/** Simulate a request captured before UTC midnight without changing the machine clock. */
public final class ActivityUsageRequestTest {
    public static void main(String[] args) throws Exception {
        ActivityUsageClient.Request request = new ActivityUsageClient.Request(Metric.USAGE, 7);
        LocalDate capturedEnd = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        for (String name : new String[] {"start", "end"}) {
            Field field = ActivityUsageClient.Request.class.getDeclaredField(name);
            field.setAccessible(true); field.set(request, name.equals("start") ? capturedEnd.minusDays(6) : capturedEnd);
        }
        QueryClient.body = "{units:'credits',data:[]}";
        BlockingQueue<ActivityUsageClient.Outcome> results = new LinkedBlockingQueue<>();
        ActivityUsageClient.fetch(new Context(), request, results::add);
        ActivityUsageClient.Outcome result = results.poll(3, TimeUnit.SECONDS);
        if (result == null || result.status != ActivityUsageClient.Status.READY
                || !result.start.equals(request.start) || !result.end.equals(request.end)
                || !QueryClient.path.contains("end_date=" + capturedEnd)
                || !result.data.end.equals(capturedEnd)) throw new AssertionError("Captured request dates were recomputed");
        System.out.println("PASS V0.42.4 captured UTC range: request, HTTP path, receipt and parsed result agree; explicit clock-boundary simulation");
    }
}
