package com.shwan.quotaglass;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;
import org.json.JSONTokener;

/** Password entry happens only on the official HTTPS page; no Javascript bridge. */
public final class LoginActivity extends Activity {

    WebView web;

    TextView status;

    Button sync;

    boolean busy;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(UiStrings.localized(base));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setDecorFitsSystemWindows(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(1);
        ThemeColors colors = new ThemeColors(this);
        root.setBackgroundColor(colors.background);
        root.setOnApplyWindowInsetsListener(
                (v, i) -> {
                    Insets x =
                            i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                    v.setPadding(x.left, x.top, x.right, x.bottom);
                    return i;
                });
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(
                UiStyle.dp(this, 20),
                UiStyle.dp(this, 12),
                UiStyle.dp(this, 20),
                UiStyle.dp(this, 12));
        TextView back = new TextView(this);
        UiStyle.font(back);
        back.setText(UiStrings.t(LoginActivity.this, "‹ 返回"));
        back.setTextColor(colors.accent);
        back.setTextSize(16);
        back.setPadding(
                UiStyle.dp(this, 16),
                UiStyle.dp(this, 8),
                UiStyle.dp(this, 16),
                UiStyle.dp(this, 8));
        back.setMinHeight(UiStyle.dp(this, 48));
        back.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(back);
        UiStyle.textAction(back);
        UiHaptics.bind(back, v -> finish());
        TextView title = new TextView(this);
        UiStyle.font(title);
        title.setText(UiStrings.t(LoginActivity.this, "连接 ChatGPT"));
        title.setTextColor(colors.fg);
        title.setTextSize(18);
        title.setGravity(Gravity.END);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(bar);
        status = new TextView(this);
        UiStyle.font(status);
        status.setTextColor(colors.muted);
        status.setTextSize(13);
        status.setPadding(UiStyle.dp(this, 20), 0, UiStyle.dp(this, 20), UiStyle.dp(this, 12));
        status.setText(UiStrings.t(LoginActivity.this, "网页登录 · 连接"));
        root.addView(status);
        web = new WebView(this);
        web.setBackgroundColor(colors.background);
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        sync = new Button(this);
        UiStyle.font(sync);
        sync.setAllCaps(false);
        sync.setTextColor(colors.onAccent);
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(colors.accent);
        fill.setCornerRadius(UiStyle.dp(this, 18));
        sync.setBackground(new RippleDrawable(ColorStateList.valueOf(colors.tint), fill, null));
        UiStyle.touch(sync);
        sync.setMinHeight(UiStyle.dp(this, 54));
        sync.setTextSize(16);
        sync.setPadding(
                UiStyle.dp(this, 16),
                UiStyle.dp(this, 12),
                UiStyle.dp(this, 16),
                UiStyle.dp(this, 12));
        sync.setText(UiStrings.t(LoginActivity.this, "登录完成，连接额度查询"));
        LinearLayout.LayoutParams action = new LinearLayout.LayoutParams(-1, -2);
        action.setMargins(
                UiStyle.dp(this, 20),
                UiStyle.dp(this, 12),
                UiStyle.dp(this, 20),
                UiStyle.dp(this, 18));
        root.addView(sync, action);
        setContentView(root);
        UiStyle.systemBars(this, ThemeColors.isDark(this));
        root.requestApplyInsets();
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
        web.setWebViewClient(
                new WebViewClient() {

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) {
                        if (!r.isForMainFrame()) return false;
                        Uri u = r.getUrl();
                        String h = u.getHost();
                        boolean allowed =
                                "https".equals(u.getScheme())
                                        && h != null
                                        && (h.equals("chatgpt.com")
                                                || h.equals("auth.openai.com")
                                                || h.equals("auth0.openai.com")
                                                || h.equals("accounts.google.com")
                                                || h.equals("login.live.com")
                                                || h.equals("login.microsoftonline.com")
                                                || h.equals("appleid.apple.com"));
                        if (!allowed)
                            status.setText(UiStrings.t(LoginActivity.this, "已阻止跳转到非登录站点"));
                        return !allowed;
                    }

                    @Override
                    public void onPageFinished(WebView w, String url) {
                        status.setText(
                                UiStrings.t(
                                        LoginActivity.this,
                                        "官方页面 · " + Uri.parse(url).getHost() + " · 凭据加密存于本机"));
                    }
                });
        UiHaptics.bind(sync, v -> connect());
        web.loadUrl("https://chatgpt.com/");
    }

    void connect() {
        if (busy) return;
        Uri u = Uri.parse(web.getUrl() == null ? "" : web.getUrl());
        if (!"https".equals(u.getScheme()) || !"chatgpt.com".equals(u.getHost())) {
            status.setText(UiStrings.t(LoginActivity.this, "请先完成登录并返回 chatgpt.com 页面"));
            return;
        }
        busy = true;
        sync.setEnabled(false);
        status.setText(
                UiStrings.t(
                        LoginActivity
                                .this, // evaluateJavascript does not await Promises; use a bounded
                        "正在连接账户…"));
        // page-local result then read it.
        web.evaluateJavascript(
                "window.__quotaResult=null;(async()=>{try{if(location.origin!=='https://chatgpt.com'){window.__quotaResult={error:1};return;}const"
                    + " r=await fetch('/api/auth/session',{credentials:'same-origin'});const"
                    + " s=r.ok?await"
                    + " r.json():{};window.__quotaResult={token:s.accessToken||''};}catch(e){window.__quotaResult={error:1};}})();",
                v -> read(0));
    }

    void read(int attempt) {
        if (isFinishing() || isDestroyed()) return;
        new Handler(Looper.getMainLooper())
                .postDelayed(
                        () -> {
                            if (isFinishing() || isDestroyed()) return;
                            Uri u = Uri.parse(web.getUrl() == null ? "" : web.getUrl());
                            if (!"https".equals(u.getScheme())
                                    || !"chatgpt.com".equals(u.getHost())) {
                                fail();
                                return;
                            }
                            web.evaluateJavascript(
                                    "JSON.stringify(window.__quotaResult)",
                                    value -> {
                                        if (isFinishing() || isDestroyed()) return;
                                        try {
                                            Object decoded = new JSONTokener(value).nextValue();
                                            if (!(decoded instanceof String)) {
                                                if (attempt < 20) {
                                                    read(attempt + 1);
                                                    return;
                                                }
                                                throw new Exception();
                                            }
                                            JSONObject result = new JSONObject((String) decoded);
                                            String token = result.optString("token", "");
                                            if (!com.shwan.quotaglass.data.SessionToken.wellFormed(
                                                    token)) throw new Exception();
                                            Vault.save(this, token);
                                            Surfaces.refresh(this);
                                            web.evaluateJavascript(
                                                    "delete window.__quotaResult", null);
                                            CookieManager.getInstance().flush();
                                            new Thread(
                                                            () -> {
                                                                com.shwan.quotaglass.repository
                                                                                .QuotaRepository
                                                                                .Receipt
                                                                        receipt =
                                                                                QueryClient.query(
                                                                                        this,
                                                                                        false);
                                                                runOnUiThread(
                                                                        () -> {
                                                                            if (isFinishing()
                                                                                    || isDestroyed())
                                                                                return;
                                                                            synchronized (
                                                                                    Vault.class) {
                                                                                if (!QueryState
                                                                                        .current(
                                                                                                this,
                                                                                                receipt)) {
                                                                                    busy = false;
                                                                                    sync.setEnabled(
                                                                                            true);
                                                                                    return;
                                                                                }
                                                                                status.setText(
                                                                                        UiStrings.t(
                                                                                                LoginActivity
                                                                                                        .this,
                                                                                                FailureAdvice
                                                                                                        .message(
                                                                                                                receipt.snapshot
                                                                                                                        .error)));
                                                                            }
                                                                            if (receipt.snapshot
                                                                                            .error
                                                                                    == com.shwan
                                                                                            .quotaglass
                                                                                            .core
                                                                                            .QuotaSnapshot
                                                                                            .Error
                                                                                            .NONE) {
                                                                                finish();
                                                                            } else {
                                                                                busy = false;
                                                                                sync.setEnabled(
                                                                                        true);
                                                                            }
                                                                        });
                                                            },
                                                            "quota-login")
                                                    .start();
                                        } catch (Exception e) {
                                            fail();
                                        }
                                    });
                        },
                        500);
    }

    void fail() {
        busy = false;
        sync.setEnabled(true);
        status.setText(UiStrings.t(LoginActivity.this, "未能读取登录会话，请确认已完成官方登录；网页验证受阻时无法连接。"));
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.stopLoading();
            web.destroy();
        }
        super.onDestroy();
    }
}
