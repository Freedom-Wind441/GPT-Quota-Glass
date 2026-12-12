package com.shwan.quotaglass;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import com.shwan.quotaglass.core.ClaudeHomeState;
import com.shwan.quotaglass.core.ClaudeReading;
import com.shwan.quotaglass.core.ClaudeSessionFence;
import com.shwan.quotaglass.data.ClaudeWebParser;

import java.io.IOException;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/** A separate process and WebView directory keep Claude and Codex sessions apart. */
public final class ClaudeWebActivity extends Activity {

    private ThemeColors colors;

    private TextView five, week, message, orgName, updated;

    private WebView web;

    private volatile int generation;

    private String selectedOrg, selectedName;

    private String shownCookie;

    private Intent resultData;

    private boolean returnOnSuccess;

    private byte[] fenceSalt;

    private String previousBinding;

    private long requestGeneration;

    private boolean invalidated;

    private boolean historyClearPending;

    private boolean monitorPending;

    private boolean queryPending;

    private Switch reminders;

    private SeekBar slider;

    private final ArrayList<View> actions = new ArrayList<>();

    private boolean alive(int ticket) {
        return ticket == generation && !isFinishing() && !isDestroyed();
    }

    private void enableActions(boolean enabled) {
        for (View v : actions) v.setEnabled(enabled);
        if (slider != null && reminders != null)
            slider.setEnabled(enabled && reminders.isChecked());
    }

    private void monitorCommand(Runnable work, Runnable complete) {
        if (monitorPending || historyClearPending) return;
        final int ticket = ++generation;
        queryPending = false;
        monitorPending = true;
        enableActions(false);
        ClaudeMonitor.execute(
                () -> {
                    boolean ok = true;
                    try {
                        work.run();
                    } catch (RuntimeException e) {
                        ok = false;
                    }
                    final boolean success = ok;
                    runOnUiThread(
                            () -> {
                                if (!alive(ticket)) return;
                                monitorPending = false;
                                enableActions(true);
                                if (success) complete.run();
                                else if (message != null)
                                    message.setText(UiStrings.t(this, "操作失败，请重试"));
                            });
                });
    }

    private void invalidateThen(Runnable complete) {
        // The return value is invalidated immediately, even if rotation/back occurs during I/O.
        invalidateReturnedReading();
        monitorCommand(() -> ClaudeMonitor.invalidate(getApplicationContext()), complete);
    }

    @Override
    protected void attachBaseContext(Context base) {
        UiPreferences.load(base);
        super.attachBaseContext(UiStrings.localized(base));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onCreate(Bundle state) {
        ClaudeWebEnvironment.initialize();
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher()
                    .registerOnBackInvokedCallback(
                            OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        fenceSalt = getIntent().getByteArrayExtra("fence_salt");
        requestGeneration = getIntent().getLongExtra("request_generation", 0);
        if (fenceSalt == null || fenceSalt.length != 32 || requestGeneration <= 0) {
            finish();
            return;
        }
        resultData = new Intent().putExtra("request_generation", requestGeneration);
        setResult(RESULT_OK, resultData);
        previousBinding = getIntent().getStringExtra("previous_binding");
        colors = new ThemeColors(this);
        getWindow().setDecorFitsSystemWindows(false);
        String requested = getIntent().getStringExtra("organization_id");
        if (requested != null
                && requested.matches(
                        "(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))
            selectedOrg = requested;
        returnOnSuccess = getIntent().getBooleanExtra("return_on_success", false);
        if (state != null) {
            Intent saved = state.getParcelable("returned_result");
            if (saved != null && saved.getLongExtra("request_generation", 0) == requestGeneration)
                resultData = saved;
            selectedOrg = state.getString("selected_org", selectedOrg);
            selectedName = state.getString("selected_name");
            previousBinding = state.getString("previous_binding", previousBinding);
            invalidated = state.getBoolean("reading_invalidated", false);
            setResult(RESULT_OK, resultData);
        }
        dashboard();
        if (state == null && getIntent().getBooleanExtra("disconnect", false)) {
            confirmLogout();
            return;
        }
        if (state != null && state.getBoolean("operation_pending", false))
            message.setText(UiStrings.t(this, "请先刷新当前组织"));
        if (state != null && state.getBoolean("in_login", false)) {
            showLogin(false);
            Bundle savedWeb = state.getBundle("web_state");
            if (savedWeb == null || web.restoreState(savedWeb) == null)
                web.loadUrl("https://claude.ai/login");
        } else if (state == null && getIntent().getBooleanExtra("start_login", false)) login();
        else if ((state == null && getIntent().getBooleanExtra("auto_refresh", false))
                || (state != null && state.getBoolean("query_pending", false))) organizations();
    }

    private LinearLayout root() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setBackgroundColor(colors.background);
        v.setOnApplyWindowInsetsListener(
                (x, i) -> {
                    Insets p =
                            i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                    x.setPadding(p.left, p.top, p.right, p.bottom);
                    return i;
                });
        setContentView(v);
        UiStyle.systemBars(this, ThemeColors.isDark(this));
        v.requestApplyInsets();
        return v;
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        UiStyle.font(t);
        t.setText(UiStrings.t(this, s));
        t.setTextSize(size);
        t.setTextColor(colors.fg);
        t.setPadding(0, UiStyle.dp(this, 10), 0, UiStyle.dp(this, 10));
        return t;
    }

    private Button button(String s) {
        Button b = new Button(this);
        UiStyle.font(b);
        b.setText(UiStrings.t(this, s));
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(UiStyle.dp(this, 48));
        actions.add(b);
        return b;
    }

    private void dashboard() {
        generation++;
        web = null;
        actions.clear();
        LinearLayout outer = root();
        ScrollView sc = new ScrollView(this);
        outer.addView(sc);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = UiStyle.dp(this, 20);
        body.setPadding(pad, pad, pad, pad);
        sc.addView(body);
        Button back = button("‹ 返回");
        back.setOnClickListener(v -> onBackPressed());
        body.addView(back);
        body.addView(text("Claude", 24));
        orgName = text("未选择组织", 16);
        if (selectedName != null) orgName.setText(selectedName);
        body.addView(orgName);
        five = text("5H · —", 19);
        week = text("本周 · —", 19);
        updated = text("", 14);
        message = text("", 14);
        body.addView(five);
        body.addView(week);
        body.addView(updated);
        body.addView(message);
        if (ClaudeMonitor.scheduleError(this))
            message.setText(UiStrings.t(this, "后台重查安排失败，请稍后手动刷新"));
        Button login = button("登录 Claude");
        login.setOnClickListener(v -> login());
        body.addView(login);
        Button query = button("刷新额度");
        query.setOnClickListener(v -> organizations());
        body.addView(query);
        Button change = button("切换组织");
        change.setOnClickListener(
                v ->
                        invalidateThen(
                                () -> {
                                    shownCookie = null;
                                    selectedOrg = null;
                                    selectedName = null;
                                    orgName.setText(UiStrings.t(this, "未选择组织"));
                                    organizations();
                                }));
        body.addView(change);
        Button signout = button("退出 Claude");
        signout.setOnClickListener(v -> confirmLogout());
        body.addView(signout);
        Button clearHistory = button("清除当前登录记录");
        clearHistory.setOnClickListener(v -> confirmClearHistory());
        body.addView(clearHistory);
        reminders = new Switch(this);
        UiStyle.font(reminders);
        reminders.setText(UiStrings.t(this, "Claude 低额度与恢复提醒"));
        reminders.setTextColor(colors.fg);
        reminders.setMinHeight(UiStyle.dp(this, 48));
        reminders.setChecked(ClaudeMonitor.enabled(this));
        body.addView(reminders);
        actions.add(reminders);
        TextView threshold = text("提醒阈值", 14);
        threshold.setText(UiStrings.t(this, "提醒阈值") + " · " + ClaudeMonitor.threshold(this) + "%");
        body.addView(threshold);
        slider = new SeekBar(this);
        slider.setMax(100);
        slider.setProgress(ClaudeMonitor.threshold(this));
        slider.setEnabled(reminders.isChecked());
        body.addView(slider);
        actions.add(slider);
        slider.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {

                    public void onStartTrackingTouch(SeekBar v) {}

                    public void onStopTrackingTouch(SeekBar v) {}

                    public void onProgressChanged(SeekBar v, int n, boolean user) {
                        if (user) {
                            ClaudeMonitor.execute(
                                    () -> ClaudeMonitor.setThreshold(getApplicationContext(), n));
                            threshold.setText(
                                    UiStrings.t(ClaudeWebActivity.this, "提醒阈值") + " · " + n + "%");
                        }
                    }
                });
        reminders.setOnCheckedChangeListener(
                (v, on) ->
                        monitorCommand(
                                () -> ClaudeMonitor.setEnabled(getApplicationContext(), on),
                                () -> {
                                    slider.setEnabled(on);
                                    if (ClaudeMonitor.scheduleError(this))
                                        message.setText(UiStrings.t(this, "后台重查安排失败，请稍后手动刷新"));
                                    else if (!on) message.setText("");
                                    if (on
                                            && Build.VERSION.SDK_INT >= 33
                                            && checkSelfPermission(
                                                            "android.permission.POST_NOTIFICATIONS")
                                                    != 0)
                                        requestPermissions(
                                                new String[] {
                                                    "android.permission.POST_NOTIFICATIONS"
                                                },
                                                81);
                                }));
        Button imported = button("手动导入用量文件");
        imported.setOnClickListener(
                v -> startActivity(new Intent(this, ClaudeStatusActivity.class)));
        body.addView(imported);
        restoreReading();
    }

    private void restoreReading() {
        if (resultData == null || resultData.getBooleanExtra("clear_reading", false)) return;
        long at = resultData.getLongExtra("observed", 0);
        if (at <= 0) return;
        String binding = resultData.getStringExtra("session_binding");
        String key = cookie();
        if (binding == null
                || key == null
                || !binding.equals(ClaudeSessionFence.fingerprint(fenceSalt, key))) {
            invalidateReturnedReading();
            return;
        }
        shownCookie = key;
        five.setText(
                window(
                        "5H",
                        resultData.getDoubleExtra("five", -1),
                        resultData.getLongExtra("five_reset", 0)));
        week.setText(
                window(
                        UiStrings.t(this, "本周"),
                        resultData.getDoubleExtra("week", -1),
                        resultData.getLongExtra("week_reset", 0)));
        updated.setText(
                UiStrings.t(this, "查询时间")
                        + " · "
                        + new SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault())
                                .format(new Date(at)));
    }

    private void login() {
        invalidateThen(
                () -> {
                    previousBinding = null;
                    shownCookie = null;
                    selectedOrg = null;
                    selectedName = null;
                    showLogin();
                });
    }

    private void showLogin() {
        showLogin(true);
    }

    private void showLogin(boolean navigate) {
        generation++;
        actions.clear();
        LinearLayout outer = root();
        Button done = button("完成登录");
        done.setOnClickListener(
                v -> {
                    destroyWeb();
                    monitorCommand(
                            () -> CookieManager.getInstance().flush(),
                            () -> {
                                dashboard();
                                organizations();
                            });
                });
        outer.addView(done);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
        web.setWebViewClient(
                new WebViewClient() {

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                        if (!req.isForMainFrame()) return false;
                        Uri u = req.getUrl();
                        String host = u.getHost();
                        if (!"https".equalsIgnoreCase(u.getScheme()) || host == null) return true;
                        host = host.toLowerCase(Locale.ROOT);
                        if (host.equals("claude.ai")
                                || host.endsWith(".claude.ai")
                                || host.equals("anthropic.com")
                                || host.endsWith(".anthropic.com")
                                || host.equals("accounts.google.com")) return false;
                        return true;
                    }
                });
        outer.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        if (navigate) web.loadUrl("https://claude.ai/login");
    }

    private void destroyWeb() {
        if (web != null) {
            web.stopLoading();
            ViewParent parent = web.getParent();
            if (parent instanceof ViewGroup) ((ViewGroup) parent).removeView(web);
            web.destroy();
            web = null;
        }
    }

    private void clearDisplay() {
        five.setText("5H · —");
        week.setText(UiStrings.t(this, "本周") + " · —");
        updated.setText("");
    }

    private String cookie() {
        return ClaudeWebParser.sessionCookie(
                CookieManager.getInstance().getCookie("https://claude.ai/"));
    }

    private boolean valid(int ticket, String original) {
        if (ticket != generation || isFinishing() || isDestroyed()) return false;
        if (!original.equals(cookie())) {
            invalidateThen(
                    () -> {
                        reportError(ClaudeHomeState.Error.NEED_LOGIN);
                        shownCookie = null;
                        clearDisplay();
                        message.setText(UiStrings.t(this, "登录状态已变化，请重试"));
                    });
            return false;
        }
        return true;
    }

    private void organizations() {
        if (monitorPending || historyClearPending || queryPending) return;
        final int ticket = ++generation;
        queryPending = true;
        final String key = cookie();
        if (key == null || !key.equals(shownCookie)) clearDisplay();
        if (key == null) {
            invalidateThen(
                    () -> {
                        reportError(ClaudeHomeState.Error.NEED_LOGIN);
                        selectedOrg = null;
                        selectedName = null;
                        orgName.setText(UiStrings.t(this, "未选择组织"));
                        message.setText(UiStrings.t(this, "请先登录 Claude"));
                    });
            return;
        }
        String binding = ClaudeSessionFence.fingerprint(fenceSalt, key);
        if (previousBinding != null && !previousBinding.equals(binding)) {
            invalidateThen(
                    () -> {
                        previousBinding = null;
                        selectedOrg = null;
                        selectedName = null;
                        orgName.setText(UiStrings.t(this, "未选择组织"));
                        organizations();
                    });
            return;
        }
        message.setText(UiStrings.t(this, "正在获取组织…"));
        new Thread(
                        () -> {
                            try {
                                ClaudeWebParser.Org[] orgs =
                                        ClaudeWebParser.organizations(
                                                ClaudeWebTransport.organizations(key));
                                runOnUiThread(
                                        () -> {
                                            if (valid(ticket, key))
                                                selectOrganization(ticket, key, orgs);
                                        });
                            } catch (Exception e) {
                                failed(ticket, key, e);
                            }
                        },
                        "claude-organizations")
                .start();
    }

    private void selectOrganization(int ticket, String key, ClaudeWebParser.Org[] orgs) {
        if (orgs.length == 0) {
            invalidateThen(
                    () -> {
                        reportError(ClaudeHomeState.Error.PAYLOAD);
                        message.setText(UiStrings.t(this, "未找到可查询的组织"));
                    });
            return;
        }
        if (selectedOrg != null) {
            for (ClaudeWebParser.Org o : orgs)
                if (o.id.equals(selectedOrg)) {
                    usage(ticket, key, o);
                    return;
                }
            invalidateThen(
                    () -> {
                        selectedOrg = null;
                        selectedName = null;
                        if (valid(generation, key)) selectOrganization(generation, key, orgs);
                    });
            return;
        }
        if (orgs.length == 1) {
            usage(ticket, key, orgs[0]);
            return;
        }
        String[] names = new String[orgs.length];
        for (int i = 0; i < orgs.length; i++)
            names[i] = orgs[i].name + (orgs[i].chat ? "" : " · API");
        message.setText(UiStrings.t(this, "请选择组织"));
        new AlertDialog.Builder(this)
                .setTitle(UiStrings.t(this, "选择 Claude 组织"))
                .setItems(
                        names,
                        (d, which) -> {
                            if (valid(ticket, key)) usage(ticket, key, orgs[which]);
                        })
                .setNegativeButton(UiStrings.t(this, "取消"), (d, w) -> queryPending = false)
                .setOnCancelListener(d -> queryPending = false)
                .show();
    }

    private void usage(int ticket, String key, ClaudeWebParser.Org o) {
        selectedOrg = o.id;
        selectedName = o.name;
        orgName.setText(o.name);
        message.setText(UiStrings.t(this, "正在查询…"));
        new Thread(
                        () -> {
                            final long epoch =
                                    ClaudeMonitor.beginForeground(
                                            () ->
                                                    ticket == generation
                                                            && !isFinishing()
                                                            && !isDestroyed());
                            if (epoch == 0) return;
                            try {
                                ClaudeWebParser.Usage result =
                                        ClaudeWebParser.usage(ClaudeWebTransport.usage(o.id, key));
                                long observed = System.currentTimeMillis();
                                ClaudeReading reading =
                                        ClaudeReading.create(
                                                o.name,
                                                result.five.used.isPresent()
                                                        ? result.five.used.getAsDouble()
                                                        : -1,
                                                result.week.used.isPresent()
                                                        ? result.week.used.getAsDouble()
                                                        : -1,
                                                result.five.resetMillis.isPresent()
                                                        ? result.five.resetMillis.getAsLong()
                                                        : 0,
                                                result.week.resetMillis.isPresent()
                                                        ? result.week.resetMillis.getAsLong()
                                                        : 0,
                                                observed);
                                if (reading == null) {
                                    runOnUiThread(
                                            () -> {
                                                if (valid(ticket, key)) {
                                                    reportError(ClaudeHomeState.Error.PAYLOAD);
                                                    message.setText(UiStrings.t(this, "暂无可读取额度"));
                                                }
                                            });
                                    return;
                                }
                                ClaudeMonitor.Receipt recorded = null;
                                boolean storageError = false;
                                try {
                                    recorded =
                                            ClaudeMonitor.observe(
                                                    this,
                                                    key,
                                                    o.id,
                                                    reading,
                                                    epoch,
                                                    () ->
                                                            ticket == generation
                                                                    && !isFinishing()
                                                                    && !isDestroyed(),
                                                    false);
                                    if (recorded == null) storageError = true;
                                } catch (Exception problem) {
                                    storageError = true;
                                }
                                final ClaudeMonitor.Receipt receipt = recorded;
                                final boolean historyError = storageError;
                                runOnUiThread(
                                        () -> {
                                            if (!valid(ticket, key)) return;
                                            if (!ClaudeMonitor.current(epoch)) {
                                                queryPending = false;
                                                message.setText(UiStrings.t(this, "请先刷新当前组织"));
                                                return;
                                            }
                                            five.setText(window("5H", result.five));
                                            week.setText(
                                                    window(UiStrings.t(this, "本周"), result.week));
                                            queryPending = false;
                                            shownCookie = key;
                                            invalidated = false;
                                            previousBinding =
                                                    ClaudeSessionFence.fingerprint(fenceSalt, key);
                                            resultData =
                                                    new Intent()
                                                            .putExtra(
                                                                    "request_generation",
                                                                    requestGeneration)
                                                            .putExtra(
                                                                    "session_binding",
                                                                    previousBinding)
                                                            .putExtra(
                                                                    "organization",
                                                                    reading.organization)
                                                            .putExtra("organization_id", o.id)
                                                            .putExtra("five", reading.fiveUsed)
                                                            .putExtra("week", reading.weekUsed)
                                                            .putExtra(
                                                                    "five_reset", reading.fiveReset)
                                                            .putExtra(
                                                                    "week_reset", reading.weekReset)
                                                            .putExtra(
                                                                    "observed", reading.observedAt)
                                                            .putExtra(
                                                                    "history_error", historyError);
                                            if (receipt != null) {
                                                int count = receipt.samples.size();
                                                int[] windows = new int[count];
                                                long[] times = new long[count],
                                                        resets = new long[count];
                                                double[] values = new double[count];
                                                for (int i = 0; i < count; i++) {
                                                    ClaudeHistoryStore.Sample s =
                                                            receipt.samples.get(i);
                                                    windows[i] = s.window;
                                                    times[i] = s.at;
                                                    resets[i] = s.reset;
                                                    values[i] = s.used;
                                                }
                                                resultData
                                                        .putExtra("history_windows", windows)
                                                        .putExtra("history_times", times)
                                                        .putExtra("history_resets", resets)
                                                        .putExtra("history_used", values);
                                            }
                                            ClaudeSnapshot.save(this, o.id, reading);
                                            setResult(RESULT_OK, resultData);
                                            updated.setText(
                                                    UiStrings.t(this, "查询时间")
                                                            + " · "
                                                            + new SimpleDateFormat(
                                                                            "MM-dd HH:mm:ss",
                                                                            Locale.getDefault())
                                                                    .format(new Date(observed)));
                                            message.setText(
                                                    historyError
                                                            ? UiStrings.t(this, "记录保存失败")
                                                            : ClaudeMonitor.scheduleError(this)
                                                                    ? UiStrings.t(
                                                                            this,
                                                                            "后台重查安排失败，请稍后手动刷新")
                                                                    : "");
                                            if (returnOnSuccess) finish();
                                        });
                            } catch (Exception e) {
                                failed(ticket, key, e);
                            }
                        },
                        "claude-usage")
                .start();
    }

    private String window(String label, ClaudeWebParser.Window w) {
        String value =
                w.used.isPresent()
                        ? UiStrings.t(this, "已用")
                                + " "
                                + new BigDecimal(Double.toString(w.used.getAsDouble()))
                                        .stripTrailingZeros()
                                        .toPlainString()
                                + "%"
                        : "—";
        String reset =
                w.resetMillis.isPresent()
                        ? new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                                .format(new Date(w.resetMillis.getAsLong()))
                        : "—";
        return label
                + " · "
                + value
                + "\n"
                + UiStrings.t(this, "重置")
                + " · "
                + reset
                + (w.invalid ? " · " + UiStrings.t(this, "部分数据无效") : "");
    }

    private String window(String label, double used, long reset) {
        String value =
                used >= 0
                        ? UiStrings.t(this, "已用")
                                + " "
                                + new BigDecimal(Double.toString(used))
                                        .stripTrailingZeros()
                                        .toPlainString()
                                + "%"
                        : "—";
        return label
                + " · "
                + value
                + "\n"
                + UiStrings.t(this, "重置")
                + " · "
                + (reset > 0
                        ? new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                                .format(new Date(reset))
                        : "—");
    }

    private void failed(int ticket, String key, Exception e) {
        final String s =
                e instanceof ClaudeWebTransport.HttpStatus
                        ? ((ClaudeWebTransport.HttpStatus) e).code == 401
                                ? "登录已失效，请重新登录"
                                : ((ClaudeWebTransport.HttpStatus) e).code == 403
                                        ? "访问被拒绝或需要网页验证"
                                        : ((ClaudeWebTransport.HttpStatus) e).code == 429
                                                ? "请求过于频繁，请稍后重试"
                                                : "查询失败（HTTP "
                                                        + ((ClaudeWebTransport.HttpStatus) e).code
                                                        + "）"
                        : "网络异常或返回数据无法识别";
        final ClaudeHomeState.Error error =
                e instanceof ClaudeWebTransport.HttpStatus
                        ? ClaudeHomeState.fromHttp(((ClaudeWebTransport.HttpStatus) e).code)
                        : e instanceof IOException
                                ? ClaudeHomeState.Error.NETWORK
                                : ClaudeHomeState.Error.PAYLOAD;
        runOnUiThread(
                () -> {
                    if (valid(ticket, key)) {
                        reportError(error);
                        message.setText(UiStrings.t(this, s));
                    }
                });
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle(UiStrings.t(this, "退出 Claude？"))
                .setMessage(UiStrings.t(this, "清除 Claude 登录状态并停止提醒；历史记录保留。"))
                .setNegativeButton(UiStrings.t(this, "取消"), null)
                .setPositiveButton(
                        UiStrings.t(this, "退出"),
                        (d, w) ->
                                invalidateThen(
                                        () -> {
                                            shownCookie = null;
                                            selectedOrg = null;
                                            selectedName = null;
                                            previousBinding = null;
                                            clearDisplay();
                                            orgName.setText(UiStrings.t(this, "未选择组织"));
                                            final int ticket = generation;
                                            monitorPending = true;
                                            enableActions(false);
                                            CookieManager.getInstance()
                                                    .removeAllCookies(
                                                            value -> {
                                                                CookieManager.getInstance().flush();
                                                                WebSessionCleanup.clear(this, web);
                                                                if (!alive(ticket)) return;
                                                                monitorPending = false;
                                                                enableActions(true);
                                                                message.setText(
                                                                        UiStrings.t(
                                                                                this,
                                                                                "已退出 Claude"));
                                                            });
                                            WebStorage.getInstance().deleteAllData();
                                        }))
                .show();
    }

    private void confirmClearHistory() {
        if (historyClearPending || monitorPending) return;
        historyClearPending = true;
        enableActions(false);
        final int ticket = generation;
        final String org = selectedOrg;
        new Thread(
                        () -> {
                            ClaudeMonitor.HistoryTarget target = null;
                            try {
                                target = ClaudeMonitor.historyTarget(this, cookie(), org);
                            } catch (Exception ignored) {
                                Diagnostics.failure("ClaudeWebActivity-fallback", ignored);
                            }
                            final ClaudeMonitor.HistoryTarget selected = target;
                            runOnUiThread(
                                    () -> {
                                        if (isFinishing() || isDestroyed()) return;
                                        if (ticket != generation) {
                                            historyClearPending = false;
                                            enableActions(true);
                                            return;
                                        }
                                        if (selected == null) {
                                            historyClearPending = false;
                                            enableActions(true);
                                            message.setText(UiStrings.t(this, "请先刷新当前组织"));
                                            return;
                                        }
                                        new AlertDialog.Builder(this)
                                                .setTitle(UiStrings.t(this, "清除当前登录记录？"))
                                                .setMessage(
                                                        UiStrings.t(this, "只删除当前登录与组织下的记录；其他记录保留。"))
                                                .setNegativeButton(
                                                        UiStrings.t(this, "取消"),
                                                        (d, w) -> {
                                                            historyClearPending = false;
                                                            enableActions(true);
                                                        })
                                                .setOnCancelListener(
                                                        d -> {
                                                            historyClearPending = false;
                                                            enableActions(true);
                                                        })
                                                .setPositiveButton(
                                                        UiStrings.t(this, "清除"),
                                                        (d, w) -> {
                                                            // Invalidate the caller's cache before
                                                            // I/O. A recreation cannot return
                                                            // an old history snapshot if deletion
                                                            // commits after onSaveInstanceState.
                                                            resultData.putExtra(
                                                                    "history_invalidated", true);
                                                            setResult(RESULT_OK, resultData);
                                                            new Thread(
                                                                            () -> {
                                                                                boolean cleared =
                                                                                        false;
                                                                                try {
                                                                                    cleared =
                                                                                            ClaudeMonitor
                                                                                                    .clearHistoryIf(
                                                                                                            this,
                                                                                                            selected.scope,
                                                                                                            selected.epoch,
                                                                                                            () ->
                                                                                                                    ticket
                                                                                                                                    == generation
                                                                                                                            && !isFinishing()
                                                                                                                            && !isDestroyed());
                                                                                } catch (
                                                                                        Exception
                                                                                                ignored) {
                                                                                    Diagnostics
                                                                                            .failure(
                                                                                                    "ClaudeWebActivity-fallback",
                                                                                                    ignored);
                                                                                }
                                                                                final boolean
                                                                                        success =
                                                                                                cleared;
                                                                                runOnUiThread(
                                                                                        () -> {
                                                                                            if (isFinishing()
                                                                                                    || isDestroyed())
                                                                                                return;
                                                                                            if (!success) {
                                                                                                historyClearPending =
                                                                                                        false;
                                                                                                enableActions(
                                                                                                        true);
                                                                                                message
                                                                                                        .setText(
                                                                                                                UiStrings
                                                                                                                        .t(
                                                                                                                                this,
                                                                                                                                "记录未清除，请刷新后重试"));
                                                                                                return;
                                                                                            }
                                                                                            generation++;
                                                                                            resultData
                                                                                                    .putExtra(
                                                                                                            "history_cleared",
                                                                                                            true);
                                                                                            setResult(
                                                                                                    RESULT_OK,
                                                                                                    resultData);
                                                                                            finish();
                                                                                        });
                                                                            },
                                                                            "claude-clear-history")
                                                                    .start();
                                                        })
                                                .show();
                                    });
                        },
                        "claude-history-target")
                .start();
    }

    private void invalidateReturnedReading() {
        ClaudeSnapshot.clear(this);
        queryPending = false;
        invalidated = true;
        resultData =
                new Intent()
                        .putExtra("request_generation", requestGeneration)
                        .putExtra("clear_reading", true);
        setResult(RESULT_OK, resultData);
    }

    private void reportError(ClaudeHomeState.Error e) {
        queryPending = false;
        if (resultData == null)
            resultData = new Intent().putExtra("request_generation", requestGeneration);
        resultData.putExtra("query_error", e.name());
        setResult(RESULT_OK, resultData);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (request != 81) return;
        if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) {
            monitorCommand(
                    () -> {
                        if (ClaudeMonitor.enabled(this))
                            ClaudeMonitor.setEnabled(getApplicationContext(), true);
                    },
                    () -> {});
        } else if (message != null) message.setText(UiStrings.t(this, "通知权限未开启"));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        out.putBoolean("reading_invalidated", invalidated);
        out.putBoolean("in_login", web != null);
        out.putParcelable("returned_result", resultData);
        out.putString("selected_org", selectedOrg);
        out.putString("selected_name", selectedName);
        out.putString("previous_binding", previousBinding);
        if (web != null) {
            Bundle savedWeb = new Bundle();
            web.saveState(savedWeb);
            out.putBundle("web_state", savedWeb);
        }
        out.putBoolean("query_pending", queryPending);
        out.putBoolean("operation_pending", historyClearPending || monitorPending);
        super.onSaveInstanceState(out);
    }

    @Override
    public void onBackPressed() {
        if (historyClearPending || monitorPending) return;
        if (web != null) {
            if (web.canGoBack()) web.goBack();
            else {
                destroyWeb();
                dashboard();
            }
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
        destroyWeb();
        super.onDestroy();
    }
}
