package com.shwan.quotaglass;

import android.app.job.JobParameters;
import android.os.Handler;
import android.webkit.WebView;

import com.shwan.quotaglass.core.GeminiReading;

import org.json.JSONArray;
import org.json.JSONObject;

/** Actual production JobService with WebView and scheduler stand-ins. */
public final class RefreshJobTest {
    private static final String ACCOUNT = "alpha@example.test";
    private static final String URL = "https://gemini.google.com/u/2/usage?authuser=2";
    private static int checks;

    private static Object field(Object value, String key) throws Exception {
        java.lang.reflect.Field f = value.getClass().getDeclaredField(key);
        f.setAccessible(true);
        return f.get(value);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    private static JobParameters ticket(GeminiReading reading) {
        JobParameters params = new JobParameters();
        params.extras.putLong(GeminiRefresh.TICKET, reading.observedAt);
        params.extras.putString(GeminiRefresh.ACCOUNT, reading.accountKey());
        return params;
    }

    private static String result(Object run, String account) throws Exception {
        String message = new JSONObject().put("requestId", field(run, "request"))
                .put("kind", "success").put("account", account).put("tier", "Pro")
                .put("pools", new JSONArray().put(new JSONObject().put("poolType", "GXU_FIVE_HOURLY")
                        .put("percentageUsed", .35))).toString();
        return JSONObject.quote(message);
    }

    private static WebView injected(Object run) throws Exception {
        WebView web = (WebView) field(run, "web");
        check(URL.equals(web.url), "The job loads the observed account-specific URL");
        web.client.onPageStarted(web, web.url, null);
        web.client.onPageFinished(web, web.url);
        web.reply("null");
        return web;
    }

    public static void main(String[] args) throws Exception {
        SnapshotFile.clear();
        Handler.reset();
        GeminiRefreshJob job = new GeminiRefreshJob();
        GeminiReading initial = new GeminiReading(ACCOUNT, "Pro", 25d, null, 0, 0, 100);
        GeminiStore.save(job, initial, URL);
        JobParameters request = ticket(initial);
        check(job.onStartJob(request), "valid ticket starts job");
        Object run = field(job, "run");
        WebView web = injected(run);
        web.reply(result(run, "beta@example.test"));
        check(GeminiStore.published(job).observedAt == 100 && job.finished == 1
                && job.lastBroadcast.getBooleanExtra("auth", false),
                "different account blocks background publication");
        check(web.destroyed, "mismatch cleans up WebView");

        check(job.onStartJob(request), "manual retry can recreate browser fixture");
        run = field(job, "run");
        web = injected(run);
        web.reply(result(run, ACCOUNT));
        GeminiReading fresh = GeminiStore.published(job);
        check(fresh.observedAt > 100 && fresh.fiveUsed == 35d && fresh.weekUsed == null,
                "same-account success writes actual fixture readings");
        check(GeminiRefresh.CHANGED.equals(job.lastBroadcast.getAction()),
                "successful read publishes change");
        check(!job.onStartJob(request), "old ticket rejected after successful replacement");

        request = ticket(fresh);
        check(job.onStartJob(request), "new observation permits next job");
        run = field(job, "run");
        web = injected(run);
        String response = result(run, ACCOUNT);
        check(job.onStopJob(request), "Android stop requests retry");
        web.reply(response);
        check(GeminiStore.published(job).observedAt == fresh.observedAt,
                "stopped job rejects delayed callbacks");

        check(job.onStartJob(request), "stopped job can reopen");
        WebView loading = (WebView) field(field(job, "run"), "web");
        Handler.advance(20_000);
        check(loading.destroyed && job.lastBroadcast.getLongExtra(GeminiRefresh.TICKET, 0)
                == fresh.observedAt && !job.lastBroadcast.getBooleanExtra("auth", false),
                "load timeout is retryable and clears WebView");
        check(job.onStartJob(request), "network timeout does not lock the job");
        GeminiRefreshJob.foregroundEntered();
        try {
            check(field(job, "run") == null && !job.onStartJob(request),
                    "foreground query has exclusive browser write ownership");
        } finally {
            GeminiRefreshJob.foregroundExited();
        }
        System.out.println("PASS Gemini background job: " + checks + " checks");
    }
}
