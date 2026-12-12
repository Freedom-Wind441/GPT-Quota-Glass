package com.shwan.quotaglass;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.shwan.quotaglass.core.GeminiReading;
import com.shwan.quotaglass.data.GeminiWebParser;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.UUID;

/** Reads only the existing, same-account Gemini usage page. A sign-in prompt needs the UI. */
public final class GeminiRefreshJob extends JobService {

    private static int foreground;
    private static GeminiRefreshJob active;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Run run;

    static void foregroundEntered() {
        foreground++;
        if (active != null && active.run != null) active.finish(active.run, false, false);
    }

    static void foregroundExited() {
        foreground = Math.max(0, foreground - 1);
    }

    private static final class Run {
        final JobParameters job;
        final GeminiReading expected;
        final WebView web;
        final String request = UUID.randomUUID().toString();
        final String slot = "__qgGemini_" + request.replace("-", "");
        boolean started;

        Run(JobParameters job, GeminiReading expected, WebView web) {
            this.job = job;
            this.expected = expected;
            this.web = web;
        }
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        if (run != null) clear(run);
        GeminiReading reading = GeminiStore.published(this);
        String route = GeminiStore.route(this, reading);
        if (reading == null
                || reading.observedAt != params.getExtras().getLong(GeminiRefresh.TICKET)
                || !reading.accountKey()
                        .equals(params.getExtras().getString(GeminiRefresh.ACCOUNT))) return false;
        if (foreground > 0) {
            complete(params, false);
            return false;
        }
        if (!GeminiWebActivity.isUsageUrl(route)) {
            complete(params, true);
            return false;
        }
        try {
            GeminiWebActivity.initializeEnvironment();
            WebView web = new WebView(this);
            Run next = new Run(params, reading, web);
            run = next;
            active = this;
            GeminiWebActivity.configureWeb(web);
            int width = getResources().getDisplayMetrics().widthPixels;
            int height = getResources().getDisplayMetrics().heightPixels;
            web.measure(
                    View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            web.layout(0, 0, width, height);
            web.setWebViewClient(
                    new WebViewClient() {
                        @Override
                        public boolean shouldOverrideUrlLoading(
                                WebView view, WebResourceRequest request) {
                            if (!request.isForMainFrame()) return false;
                            if (GeminiWebActivity.isUsageUrl(request.getUrl().toString()))
                                return false;
                            handler.post(() -> finish(next, false, true));
                            return true;
                        }

                        @Override
                        public void onPageStarted(WebView view, String url, Bitmap icon) {
                            if (next.started) finish(next, false, true);
                        }

                        @Override
                        public void onPageFinished(WebView view, String url) {
                            if (run != next || next.started || !url.equals(view.getUrl())) return;
                            if (!GeminiWebActivity.isUsageUrl(url)) {
                                finish(next, false, true);
                                return;
                            }
                            next.started = true;
                            String script = GeminiWebActivity.bridgeScript(GeminiRefreshJob.this);
                            if (script == null) {
                                finish(next, false, false);
                                return;
                            }
                            handler.postDelayed(() -> finish(next, false, false), 20_000);
                            web.evaluateJavascript(
                                    script.replace(
                                                    "__GEMINI_REQUEST__",
                                                    JSONObject.quote(next.request))
                                            .replace(
                                                    "__GEMINI_SLOT__", JSONObject.quote(next.slot)),
                                    ignored -> poll(next));
                        }

                        @Override
                        public void onReceivedError(
                                WebView view, WebResourceRequest request, WebResourceError error) {
                            if (request.isForMainFrame()) finish(next, false, false);
                        }

                        @Override
                        public void onReceivedHttpError(
                                WebView view,
                                WebResourceRequest request,
                                WebResourceResponse response) {
                            if (!request.isForMainFrame()) return;
                            int status = response.getStatusCode();
                            finish(next, false, status == 401 || status == 403);
                        }
                    });
            handler.postDelayed(
                    () -> {
                        if (!next.started) finish(next, false, false);
                    },
                    20_000);
            web.loadUrl(route);
            return true;
        } catch (RuntimeException unavailable) {
            if (run != null) clear(run);
            Diagnostics.failure("gemini-background-web", unavailable);
            complete(params, false);
            return false;
        }
    }

    private void poll(Run next) {
        if (run != next) return;
        if (!GeminiWebActivity.isUsageUrl(next.web.getUrl())) {
            finish(next, false, true);
            return;
        }
        next.web.evaluateJavascript(
                "JSON.stringify(window[" + JSONObject.quote(next.slot) + "] || null)",
                encoded -> {
                    if (run != next) return;
                    try {
                        Object raw =
                                encoded == null
                                        ? JSONObject.NULL
                                        : new JSONTokener(encoded).nextValue();
                        if (raw == JSONObject.NULL || "null".equals(raw)) {
                            handler.postDelayed(() -> poll(next), 200);
                            return;
                        }
                        if (!(raw instanceof String)) throw new GeminiWebParser.Failure("payload");
                        JSONObject envelope = new JSONObject((String) raw);
                        if (!next.request.equals(envelope.optString("requestId"))) {
                            finish(next, false, false);
                            return;
                        }
                        if ("pending".equals(envelope.optString("kind"))) {
                            handler.postDelayed(() -> poll(next), 200);
                            return;
                        }
                        GeminiReading observed =
                                GeminiWebParser.parse(
                                        (String) raw, next.request, System.currentTimeMillis());
                        GeminiReading current = GeminiStore.published(this);
                        if (!observed.account.equals(next.expected.account)) {
                            finish(next, false, true);
                            return;
                        }
                        if (foreground != 0
                                || current == null
                                || current.observedAt != next.expected.observedAt
                                || !current.account.equals(next.expected.account)) {
                            finish(next, false, false);
                            return;
                        }
                        GeminiStore.save(
                                this, observed, GeminiWebActivity.usageUrl(next.web.getUrl()));
                        finish(next, true, false);
                    } catch (GeminiWebParser.Failure failure) {
                        finish(
                                next,
                                false,
                                "auth".equals(failure.kind) || "identity".equals(failure.kind));
                    } catch (Exception invalid) {
                        finish(next, false, false);
                    }
                });
    }

    private void finish(Run next, boolean saved, boolean auth) {
        if (run != next) return;
        clear(next);
        jobFinished(next.job, false);
        if (saved) GeminiRefresh.signal(this, GeminiRefresh.CHANGED, false);
        else complete(next.job, auth);
    }

    private void complete(JobParameters params, boolean auth) {
        sendBroadcast(
                new Intent(this, Actions.class)
                        .setAction(GeminiRefresh.COMPLETED)
                        .putExtra(
                                GeminiRefresh.TICKET,
                                params.getExtras().getLong(GeminiRefresh.TICKET))
                        .putExtra(
                                GeminiRefresh.ACCOUNT,
                                params.getExtras().getString(GeminiRefresh.ACCOUNT))
                        .putExtra("auth", auth));
    }

    private void clear(Run next) {
        run = null;
        if (active == this) active = null;
        handler.removeCallbacksAndMessages(null);
        next.web.stopLoading();
        next.web.destroy();
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        if (run == null || run.job != params) return false;
        clear(run);
        return true;
    }

    @Override
    public void onDestroy() {
        if (run != null) clear(run);
        super.onDestroy();
    }
}
