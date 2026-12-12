package com.shwan.quotaglass;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import com.shwan.quotaglass.core.GeminiReading;
import com.shwan.quotaglass.data.GeminiWebParser;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

/** User-initiated, same-origin Gemini queries with a result-only JavaScript channel. */
public final class GeminiWebActivity extends Activity {

    private static final String GEMINI_ORIGIN = "https://gemini.google.com";
    private static final long READ_TIMEOUT_MS = 20_000;
    private static final long POLL_INTERVAL_MS = 200;

    private static boolean environmentReady;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private ThemeColors colors;

    private LinearLayout root, panel, webPanel;

    private TextView status;

    private WebView web;

    private GeminiReading reading;

    private long requestGeneration, generation, deadline;
    private String requestId, slot, script;
    private boolean pending, readAfterLoad, showingWeb, history;

    private Runnable loadTimeout;

    private static boolean clearing;

    private Button refresh, login;

    static synchronized void initializeEnvironment() {
        if (!environmentReady) {
            WebView.setDataDirectorySuffix("gemini");
            environmentReady = true;
        }
    }

    @Override
    protected void attachBaseContext(Context base) {
        UiPreferences.load(base);
        super.attachBaseContext(UiStrings.localized(base));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onCreate(Bundle saved) {
        initializeEnvironment();
        super.onCreate(saved);
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher()
                    .registerOnBackInvokedCallback(
                            OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        requestGeneration = getIntent().getLongExtra("request_generation", 0);
        if (requestGeneration <= 0) {
            finish();
            return;
        }
        colors = new ThemeColors(this);
        reading = GeminiStore.current(this);
        GeminiStore.migrate(this, reading);
        history = getIntent().getBooleanExtra("history", false);
        getWindow().setDecorFitsSystemWindows(false);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(colors.background);
        root.setOnApplyWindowInsetsListener(
                (view, insets) -> {
                    Insets edge =
                            insets.getInsets(
                                    WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                    view.setPadding(edge.left, edge.top, edge.right, edge.bottom);
                    return insets;
                });
        setContentView(root);
        UiStyle.systemBars(this, ThemeColors.isDark(this));
        root.requestApplyInsets();
        Button back = button("‹ 返回");
        back.setOnClickListener(view -> onBackPressed());
        root.addView(back);
        ScrollView scroll = new ScrollView(this);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = UiStyle.dp(this, 20);
        panel.setPadding(pad, 0, pad, pad);
        scroll.addView(panel);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        webPanel = new LinearLayout(this);
        webPanel.setOrientation(LinearLayout.VERTICAL);
        root.addView(webPanel, new LinearLayout.LayoutParams(-1, 0, 1));
        webPanel.setVisibility(View.GONE);
        script = bridgeScript(this);
        dashboard("");
        returnReading(null);
        if (getIntent().getBooleanExtra("disconnect", false)) {
            disconnect();
            return;
        }
        if (clearing) {
            waitForDisconnect();
        } else if (!history) {
            if (getIntent().getBooleanExtra("start_login", false)) showWeb();
            else refresh();
        }
    }

    private void waitForDisconnect() {
        if (isFinishing() || isDestroyed()) return;
        if (clearing) handler.postDelayed(this::waitForDisconnect, 200);
        else {
            reading = null;
            dashboard("已退出");
            returnReading(null, true);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        GeminiRefreshJob.foregroundEntered();
    }

    @Override
    protected void onStop() {
        if (pending || readAfterLoad) {
            generation++;
            pending = false;
            readAfterLoad = false;
            clearJob();
            if (web != null) web.stopLoading();
            dashboard("");
            returnReading(null);
        }
        GeminiRefreshJob.foregroundExited();
        super.onStop();
    }

    static String bridgeScript(Context context) {
        String script = loadScript(context, "gemini-usage.js");
        String reader = loadScript(context, "gemini-dom.js");
        return script == null || reader == null
                ? null
                : script.replace("__GEMINI_DOM_READER__", reader);
    }

    private static String loadScript(Context context, String asset) {
        try (InputStream in = context.getAssets().open(asset);
                ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int length;
            while ((length = in.read(buffer)) != -1) bytes.write(buffer, 0, length);
            return bytes.toString("UTF-8");
        } catch (Exception error) {
            return null;
        }
    }

    private TextView text(String value, int size) {
        TextView label = new TextView(this);
        label.setText(UiStrings.t(this, value));
        label.setTextSize(size);
        label.setTextColor(colors.fg);
        label.setPadding(0, UiStyle.dp(this, 10), 0, UiStyle.dp(this, 10));
        UiStyle.font(label);
        return label;
    }

    private Button button(String label) {
        Button result = new Button(this);
        result.setText(UiStrings.t(this, label));
        result.setAllCaps(false);
        result.setMinHeight(UiStyle.dp(this, 48));
        UiStyle.font(result);
        return result;
    }

    private void dashboard(String message) {
        panel.removeAllViews();
        panel.addView(text(history ? "Gemini · 用量记录" : "Gemini", 24));
        if (reading != null) {
            panel.addView(text(reading.account, 15));
            if (history) {
                java.util.List<GeminiReading> rows = GeminiStore.observations(this, reading);
                for (int i = rows.size() - 1; i >= Math.max(0, rows.size() - 100); i--) {
                    GeminiReading row = rows.get(i);
                    panel.addView(text(time(row.observedAt), 14));
                    panel.addView(
                            text(
                                    window("5H", row.fiveUsed, row.fiveReset, row.fiveResetLabel),
                                    14));
                    panel.addView(
                            text(
                                    window(
                                            UiStrings.t(this, "本周"),
                                            row.weekUsed,
                                            row.weekReset,
                                            row.weekResetLabel),
                                    14));
                }
            } else {
                panel.addView(
                        text(
                                window(
                                        "5H",
                                        reading.fiveUsed,
                                        reading.fiveReset,
                                        reading.fiveResetLabel),
                                20));
                panel.addView(
                        text(
                                window(
                                        UiStrings.t(this, "本周"),
                                        reading.weekUsed,
                                        reading.weekReset,
                                        reading.weekResetLabel),
                                20));
                panel.addView(text("上次成功 · " + time(reading.observedAt), 14));
            }
        } else panel.addView(text("暂无额度", 18));
        status = text(message, 14);
        panel.addView(status);
        if (history) return;
        refresh = button("刷新额度");
        refresh.setOnClickListener(view -> refresh());
        refresh.setEnabled(!pending && !readAfterLoad && !clearing);
        panel.addView(refresh);
        login = button("登录或切换 Gemini 账户");
        login.setOnClickListener(view -> showWeb());
        login.setEnabled(!pending && !readAfterLoad && !clearing);
        panel.addView(login);
        Button logout = button("退出连接");
        logout.setEnabled(!pending && !readAfterLoad && !clearing);
        logout.setOnClickListener(
                view ->
                        UiStyle.show(
                                new AlertDialog.Builder(this)
                                        .setTitle(UiStrings.t(this, "退出 Gemini？"))
                                        .setMessage(UiStrings.t(this, "清除 Gemini 登录会话，历史记录保留。"))
                                        .setNegativeButton(UiStrings.t(this, "取消"), null)
                                        .setPositiveButton(
                                                UiStrings.t(this, "退出"),
                                                (dialog, which) -> disconnect())));
        panel.addView(logout);
    }

    private String window(String title, Double used, long reset, String resetLabel) {
        String number =
                used == null
                        ? "—"
                        : new BigDecimal(Double.toString(used)).stripTrailingZeros().toPlainString()
                                + "%";
        String result = title + " · " + UiStrings.t(this, "已用") + " " + number;
        result +=
                "\n"
                        + UiStrings.t(this, "重置")
                        + " · "
                        + (reset > 0 ? time(reset) : resetLabel.isEmpty() ? "—" : resetLabel);
        return result;
    }

    private static String time(long value) {
        return new SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(new Date(value));
    }

    private void ensureWeb() {
        if (web != null) return;
        web = new WebView(this);
        configureWeb(web);
        web.setWebViewClient(
                new WebViewClient() {

                    @Override
                    public boolean shouldOverrideUrlLoading(
                            WebView view, WebResourceRequest request) {
                        if (!request.isForMainFrame()) return false;
                        Uri uri = request.getUrl();
                        String host = uri.getHost();
                        return !"https".equalsIgnoreCase(uri.getScheme())
                                || !("gemini.google.com".equals(host)
                                        || "accounts.google.com".equals(host)
                                        || "myaccount.google.com".equals(host)
                                        || "consent.google.com".equals(host))
                                || (uri.getPort() != -1 && uri.getPort() != 443);
                    }

                    @Override
                    public void onPageStarted(WebView view, String url, Bitmap favicon) {
                        if (pending) fail("account_changed");
                        generation++;
                    }

                    @Override
                    public void onPageFinished(WebView view, String url) {
                        if (readAfterLoad && url.equals(view.getUrl())) {
                            handler.removeCallbacks(loadTimeout);
                            loadTimeout = null;
                            readAfterLoad = false;
                            if (geminiOrigin(url)) query();
                            else fail("auth");
                        }
                    }

                    @Override
                    public void onReceivedError(
                            WebView view, WebResourceRequest request, WebResourceError error) {
                        if (request.isForMainFrame()) {
                            readAfterLoad = false;
                            fail("network");
                        }
                    }

                    @Override
                    public void onReceivedHttpError(
                            WebView view,
                            WebResourceRequest request,
                            WebResourceResponse response) {
                        if (!request.isForMainFrame()) return;
                        int code = response.getStatusCode();
                        fail(
                                code == 429
                                        ? "limited"
                                        : code == 401 || code == 403
                                                ? "auth"
                                                : code >= 500 ? "server" : "payload");
                    }
                });
        if (webPanel.getChildCount() == 0) {
            Button read = button("读取当前网页用量");
            read.setOnClickListener(
                    view -> {
                        if (pending || readAfterLoad || clearing) return;
                        String url = web == null ? null : web.getUrl();
                        if (!geminiOrigin(url)) {
                            fail("auth");
                            return;
                        }
                        String path = Uri.parse(url).getPath();
                        if (path != null && path.matches("/(?:u/[0-9]+/)?usage/?")) query();
                        else refresh();
                    });
            webPanel.addView(read);
        }
        webPanel.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    static void configureWeb(WebView web) {
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setCacheMode(WebSettings.LOAD_NO_CACHE);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
    }

    static boolean isUsageUrl(String url) {
        if (!geminiOrigin(url)) return false;
        String path = Uri.parse(url).getPath();
        return path != null && path.matches("/(?:u/[0-9]+/)?usage/?");
    }

    private static boolean geminiOrigin(String value) {
        if (value == null) return false;
        Uri uri = Uri.parse(value);
        return "https".equalsIgnoreCase(uri.getScheme())
                && "gemini.google.com".equals(uri.getHost())
                && (uri.getPort() == -1 || uri.getPort() == 443);
    }

    static String usageUrl(String current) {
        if (!geminiOrigin(current)) return GEMINI_ORIGIN + "/usage";
        Uri uri = Uri.parse(current);
        String path = uri.getPath();
        String accountPath =
                path != null && path.matches("/u/[0-9]+(?:/.*)?")
                        ? path.replaceFirst("^(/u/[0-9]+)(?:/.*)?$", "$1")
                        : "";
        String account = uri.getQueryParameter("authuser");
        return GEMINI_ORIGIN
                + accountPath
                + "/usage"
                + (account != null && account.matches("[0-9]+") ? "?authuser=" + account : "");
    }

    private void showWeb() {
        if (pending || readAfterLoad || clearing) return;
        ensureWeb();
        showingWeb = true;
        webPanel.setVisibility(View.VISIBLE);
        if (web.getUrl() == null) web.loadUrl(usageUrl(null));
    }

    private void refresh() {
        if (pending || readAfterLoad || clearing) return;
        if (script == null) {
            fail("server");
            return;
        }
        ensureWeb();
        readAfterLoad = true;
        dashboard("正在读取 Gemini…");
        loadTimeout =
                () -> {
                    if (!readAfterLoad) return;
                    fail("network");
                    if (web != null) web.stopLoading();
                };
        handler.postDelayed(loadTimeout, READ_TIMEOUT_MS);
        web.loadUrl(usageUrl(web.getUrl()));
    }

    private void query() {
        if (pending || readAfterLoad || clearing) return;
        if (script == null) {
            fail("server");
            return;
        }
        if (!geminiOrigin(web.getUrl())) {
            fail("auth");
            return;
        }
        pending = true;
        long ticket = ++generation;
        requestId = UUID.randomUUID().toString();
        slot = "__qgGemini_" + requestId.replace("-", "");
        deadline = SystemClock.elapsedRealtime() + READ_TIMEOUT_MS;
        dashboard("正在读取 Gemini…");
        handler.postDelayed(
                () -> {
                    if (pending && alive(ticket)) fail("timeout");
                },
                READ_TIMEOUT_MS);
        String start =
                script.replace("__GEMINI_REQUEST__", JSONObject.quote(requestId))
                        .replace("__GEMINI_SLOT__", JSONObject.quote(slot));
        web.evaluateJavascript(
                start,
                ignored -> {
                    if (alive(ticket)) poll(ticket);
                });
    }

    private boolean alive(long ticket) {
        return ticket == generation && !isFinishing() && !isDestroyed() && web != null;
    }

    private void poll(long ticket) {
        if (!pending || !alive(ticket)) return;
        if (!geminiOrigin(web.getUrl())) {
            fail("auth");
            return;
        }
        if (SystemClock.elapsedRealtime() >= deadline) {
            fail("timeout");
            return;
        }
        web.evaluateJavascript(
                "JSON.stringify(window[" + JSONObject.quote(slot) + "] || null)",
                result -> {
                    if (!pending || !alive(ticket)) return;
                    if (SystemClock.elapsedRealtime() >= deadline) {
                        fail("timeout");
                        return;
                    }
                    try {
                        Object decoded =
                                result == null
                                        ? JSONObject.NULL
                                        : new JSONTokener(result).nextValue();
                        if (decoded == JSONObject.NULL || "null".equals(decoded)) {
                            handler.postDelayed(() -> poll(ticket), POLL_INTERVAL_MS);
                            return;
                        }
                        if (!(decoded instanceof String))
                            throw new GeminiWebParser.Failure("payload");
                        String raw = (String) decoded;
                        JSONObject envelope = new JSONObject(raw);
                        if (!requestId.equals(envelope.optString("requestId")))
                            throw new GeminiWebParser.Failure("stale");
                        if ("pending".equals(envelope.optString("kind"))) {
                            handler.postDelayed(() -> poll(ticket), POLL_INTERVAL_MS);
                            return;
                        }
                        GeminiReading next =
                                GeminiWebParser.parse(raw, requestId, System.currentTimeMillis());
                        GeminiStore.save(this, next, usageUrl(web.getUrl()));
                        GeminiRefresh.signal(this, GeminiRefresh.CHANGED, true);
                        reading = next;
                        pending = false;
                        clearJob();
                        showingWeb = false;
                        webPanel.setVisibility(View.GONE);
                        dashboard("查询成功");
                        returnReading(null);
                    } catch (GeminiWebParser.Failure failure) {
                        fail(failure.kind);
                    } catch (Exception invalid) {
                        fail("payload");
                    }
                });
    }

    private void clearJob() {
        if (web != null && slot != null && geminiOrigin(web.getUrl()))
            web.evaluateJavascript("delete window[" + JSONObject.quote(slot) + "]", null);
        slot = null;
        handler.removeCallbacksAndMessages(null);
        loadTimeout = null;
    }

    private void fail(String kind) {
        generation++;
        pending = false;
        readAfterLoad = false;
        clearJob();
        dashboard(errorText(kind));
        returnReading(kind);
        if ("auth".equals(kind) || "identity".equals(kind)) {
            showingWeb = true;
            webPanel.setVisibility(View.VISIBLE);
        }
    }

    static String errorText(String kind) {
        if ("auth".equals(kind)) return "请登录 Gemini 后重新读取";
        if ("identity".equals(kind)) return "无法确认当前 Google 账户";
        if ("route".equals(kind)) return "请打开 Gemini 用量页";
        if ("timeout".equals(kind)) return "读取 Gemini 超时，请重试";
        if ("account_changed".equals(kind) || "stale".equals(kind)) return "账户或页面已切换，请重试";
        if ("limited".equals(kind)) return "请求过于频繁，请稍后重试";
        if ("network".equals(kind)) return "网络异常，请重试";
        if ("server".equals(kind)) return "服务暂不可用";
        if ("unsupported".equals(kind)) return "当前账户未返回可用额度";
        return "Gemini 用量数据格式已变化";
    }

    private void returnReading(String failure) {
        returnReading(failure, false);
    }

    private void returnReading(String failure, boolean clearReading) {
        Intent result = new Intent().putExtra("request_generation", requestGeneration);
        if (reading != null) result.putExtra("gemini_reading", GeminiWebParser.save(reading));
        else if (clearReading) result.putExtra("clear_reading", true);
        if (failure != null) result.putExtra("query_error", failure);
        setResult(RESULT_OK, result);
    }

    private void disconnect() {
        generation++;
        pending = false;
        readAfterLoad = false;
        clearJob();
        clearing = true;
        GeminiStore.disconnect(this);
        GeminiRefresh.signal(this, GeminiRefresh.CHANGED, false);
        reading = null;
        returnReading(null, true);
        dashboard("正在退出…");
        if (web != null) web.stopLoading();
        CookieManager.getInstance()
                .removeAllCookies(
                        removed -> {
                            CookieManager.getInstance().flush();
                            WebSessionCleanup.clear(this, web);
                            clearing = false;
                            if (isFinishing() || isDestroyed()) return;
                            if (web != null) {
                                webPanel.removeView(web);
                                web.destroy();
                                web = null;
                            }
                            webPanel.removeAllViews();
                            webPanel.setVisibility(View.GONE);
                            showingWeb = false;
                            dashboard("已退出");
                            returnReading(null, true);
                        });
    }

    @Override
    public void onBackPressed() {
        if (showingWeb) {
            generation++;
            pending = false;
            readAfterLoad = false;
            clearJob();
            showingWeb = false;
            webPanel.setVisibility(View.GONE);
            dashboard("");
        } else finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        String previous = UiPreferences.fingerprint();
        UiPreferences.load(this);
        if (!previous.equals(UiPreferences.fingerprint())) recreate();
    }

    @Override
    protected void onDestroy() {
        generation++;
        handler.removeCallbacksAndMessages(null);
        if (web != null) {
            web.stopLoading();
            webPanel.removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
