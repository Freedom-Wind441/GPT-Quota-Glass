package com.shwan.quotaglass;

import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
import java.net.*;
import java.io.*;
import javax.net.ssl.*;
import java.security.cert.Certificate;
import org.json.*;

/** Disposable instrumentation; synthetic tokens + HTTP fixtures only, no production test seam. */
public final class SafetyRegression extends Instrumentation {
    int count;
    StringBuilder log = new StringBuilder();

    void check(boolean ok, String text) {
        if (!ok)
            throw new AssertionError(text);
        count++;
        log.append("PASS ").append(text).append('\n');
    }

    static volatile boolean fallbackSuccess = true;
    static volatile int code = 200;
    static volatile String body;
    static volatile CountDownLatch entered, release;
    static final String VALID =
            "{\"rate_limit\":{\"primary_window\":{\"used_percent\":35,\"limit_window_seconds\":18000,\"reset_at\":null},\"secondary_window\":{\"used_percent\":0,\"limit_window_seconds\":604800}}}";
    static final List<String> paths = Collections.synchronizedList(new ArrayList<String>());

    static class Connection extends HttpsURLConnection {
        Connection(URL u) {
            super(u);
        }

        public void connect() {}

        public void disconnect() {}

        public boolean usingProxy() {
            return false;
        }

        public String getCipherSuite() {
            return "TEST";
        }

        public Certificate[] getLocalCertificates() {
            return null;
        }

        public Certificate[] getServerCertificates() {
            return new Certificate[0];
        }

        @Override
        public int getResponseCode() throws IOException {
            paths.add(url.getPath());
            if (entered != null) {
                entered.countDown();
                try {
                    if (!release.await(5, TimeUnit.SECONDS))
                        throw new SocketTimeoutException("test gate timeout");
                } catch (InterruptedException e) {
                    throw new IOException(e);
                }
            }
            if (code == -1)
                throw new SocketTimeoutException("synthetic timeout");
            if (code == -2)
                throw new UnknownHostException("synthetic offline");
            if (code == 404 && fallbackSuccess && url.getPath().contains("/codex/"))
                return 200;
            return code;
        }

        public InputStream getInputStream() {
            return new ByteArrayInputStream(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    void reset(Context c) throws Exception {
        Store.p(c).edit().clear().commit();
        Vault.save(c, "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJzeW50aGV0aWMtYWNjb3VudC1BLXRva2VuLW5vdC1yZWFsIiwiZXhwIjo0MTAyNDQ0ODAwfQ.synthetic-signature");
        Store.p(c).edit().putBoolean("notify", false).putBoolean("flash", false).commit();
        body = VALID;
        code = 200;
        fallbackSuccess = true;
        entered = null;
        release = null;
        paths.clear();
    }

    JSONObject data(String token, JSONObject config) throws Exception {
        JSONObject d = new JSONObject().put("format", 1).put("config", config);
        if (token != null)
            d.put("token", token);
        return d;
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            URL.setURLStreamHandlerFactory(
                    protocol ->
                            "https".equals(protocol)
                                    ? new URLStreamHandler() {
                                        protected URLConnection openConnection(URL url)
                                                throws IOException {
                                            if (!"chatgpt.com".equals(url.getHost()))
                                                throw new IOException(
                                                        "External network disabled by test");
                                            return new Connection(url);
                                        }
                                    }
                                    : null);
            Context c = getTargetContext();
            reset(c);
            check(
                    QueryClient.run(c, false).equals("查询成功"),
                    "success fixture accepted (not real account)");
            check(
                    Store.p(c).getFloat("v1", -1) == 65 && Store.p(c).getFloat("v2", -1) == 100,
                    "units primary65 secondary100");
            check(
                    Store.snapshot(c, System.currentTimeMillis())
                                    .periods
                                    .get(0)
                                    .remaining
                                    .isPresent()
                            == false,
                    "unknown distinct from zero");
            check(!Store.p(c).contains("r1"), "unknown reset not guessed");
            for (int failure : new int[] {-2, -1, 401, 403, 429, 500}) {
                long time = Store.p(c).getLong("t1", 0);
                code = failure;
                QueryClient.run(c, false);
                check(
                        Store.p(c).getFloat("v1", -1) == 65 && Store.p(c).getLong("t1", 0) == time,
                        "failure " + failure + " retains quota and original success time");
                check(
                        !Store.p(c).getString("query_error", "").isEmpty(),
                        "failure " + failure + " marked");
            }
            code = 404;
            paths.clear();
            QueryClient.run(c, false);
            check(
                    paths.size() == 2 && paths.get(1).equals("/backend-api/codex/usage"),
                    "404 fallback only");
            fallbackSuccess = false;
            code = 404;
            long prior = Store.p(c).getLong("t1", 0);
            QueryClient.run(c, false);
            check(
                    Store.p(c).getLong("t1", 0) == prior
                            && !Store.p(c).getString("query_error", "").isEmpty(),
                    "both 404 endpoints retain old quota and report failure");
            code = 200;
            body =
                    "{\"rate_limit\":{\"primary_window\":{\"used_percent\":101,\"limit_window_seconds\":18000}}}";
            long t = Store.p(c).getLong("t1", 0);
            QueryClient.run(c, false);
            check(Store.p(c).getLong("t1", 0) == t, "illegal percent rejected before write");
            body =
                    "{\"rate_limit\":{\"primary_window\":{\"used_percent\":100,\"limit_window_seconds\":7200}}}";
            QueryClient.run(c, false);
            check(
                    Store.p(c).getFloat("v1", -1) == 0 && !Store.p(c).contains("v2"),
                    "missing API window clears prior API source, known zero preserved");
            Store.save(c, 2, 9, "手动记录");
            QueryClient.run(c, false);
            check(Store.p(c).getFloat("v2", -1) == 9, "missing window preserves manual source");
            check(Store.shortTitle(c, 1).equals("2H限额"), "nonstandard duration dynamic label");
            Map<String, ?> before = Store.p(c).getAll();
            for (JSONObject invalid :
                    new JSONObject[] {
                        data(null, new JSONObject().put("theme_seed", true)),
                        data("short", new JSONObject().put("interval", 30)),
                        data(null, new JSONObject().put("interval", 6))
                    }) {
                try {
                    BackupRestore.apply(c, invalid);
                    throw new AssertionError("invalid backup accepted");
                } catch (IllegalArgumentException expected) {
                }
                check(
                        Store.p(c).getAll().equals(before),
                        "invalid restore leaves session/cache/config intact");
            }
            BackupRestore.apply(c, data(null, new JSONObject().put("interval", 30)));
            check(
                    Vault.get(c).equals("eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJzeW50aGV0aWMtYWNjb3VudC1BLXRva2VuLW5vdC1yZWFsIiwiZXhwIjo0MTAyNDQ0ODAwfQ.synthetic-signature")
                            && Store.p(c).contains("v1"),
                    "config-only restore preserves account and quota");
            Store.p(c).edit().putBoolean("low_latched_1", true).commit();
            BackupRestore.apply(
                    c,
                    data(
                            "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJzeW50aGV0aWMtYWNjb3VudC1CLXRva2VuLW5vdC1yZWFsIiwiZXhwIjo0MTAyNDQ0ODAwfQ.synthetic-signature",
                            new JSONObject().put("theme_seed", 0xff22aa55)));
            check(
                    Vault.get(c).equals("eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJzeW50aGV0aWMtYWNjb3VudC1CLXRva2VuLW5vdC1yZWFsIiwiZXhwIjo0MTAyNDQ0ODAwfQ.synthetic-signature")
                            && !Store.p(c).contains("v1")
                            && !Store.p(c).contains("v2")
                            && !Store.p(c).contains("query_at")
                            && !Store.p(c).contains("low_latched_1"),
                    "restore B removes A cache/source/error/alert atomically");
            reset(c);
            entered = new CountDownLatch(1);
            release = new CountDownLatch(1);
            body = VALID;
            String[] response = {null};
            Thread query = new Thread(() -> response[0] = QueryClient.run(c, false));
            query.start();
            check(entered.await(5, TimeUnit.SECONDS), "old query in flight");
            BackupRestore.apply(c, data("eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJzeW50aGV0aWMtYWNjb3VudC1CLXRva2VuLW5vdC1yZWFsIiwiZXhwIjo0MTAyNDQ0ODAwfQ.synthetic-signature", new JSONObject()));
            release.countDown();
            query.join(6000);
            check(
                    !query.isAlive()
                            && response[0].contains("丢弃")
                            && !Store.p(c).contains("v1")
                            && !Store.p(c).contains("query_error"),
                    "old A response discarded after backup B");
            entered = null;
            release = null;
            QueryClient.run(c, false);
            Vault.clear(c);
            check(
                    !Vault.connected(c) && !Store.p(c).contains("v1") && !Store.p(c).contains("v2"),
                    "logout clears credentials and account data together");
            reset(c);
            entered = new CountDownLatch(1);
            release = new CountDownLatch(1);
            code = 401;
            String[] staleFailure = {null};
            Thread oldFailure = new Thread(() -> staleFailure[0] = QueryClient.run(c, false));
            oldFailure.start();
            check(entered.await(5, TimeUnit.SECONDS), "old failure in flight");
            Vault.clear(c);
            release.countDown();
            oldFailure.join(6000);
            check(
                    !oldFailure.isAlive()
                            && staleFailure[0].contains("丢弃")
                            && !Store.p(c).contains("query_error"),
                    "old authentication failure discarded after logout");
            reset(c);
            Thread one = new Thread(() -> QueryClient.run(c, false)),
                    two = new Thread(() -> QueryClient.run(c, false));
            one.start();
            two.start();
            one.join(5000);
            two.join(5000);
            check(
                    !one.isAlive() && !two.isAlive() && Store.p(c).getFloat("v1", -1) == 65,
                    "concurrent query serialized (two requests, no dedup promise)");
            result.putString(
                    "stream",
                    log + "DEVICE PASS " + count + " safety assertions; synthetic sources only\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable e) {
            result.putString(
                    "stream", log + "DEVICE FAIL " + android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
