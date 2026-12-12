package com.shwan.quotaglass;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.shwan.quotaglass.data.ClaudeStatusParser;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Candidate: import sanitized Claude Code statusline data. No Claude login or account storage. */
public final class ClaudeStatusActivity extends Activity {

    private static final int PICK = 460, MAX_BYTES = 262144;

    private ThemeColors colors;

    private TextView five, week, capture, message;

    private int request;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(UiStrings.localized(base));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onCreate(Bundle state) {
        super.onCreate(state);
        colors = new ThemeColors(this);
        getWindow().setDecorFitsSystemWindows(false);
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(colors.background);
        outer.setOnApplyWindowInsetsListener(
                (v, i) -> {
                    Insets x =
                            i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                    v.setPadding(x.left, x.top, x.right, x.bottom);
                    return i;
                });
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        outer.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = UiStyle.dp(this, 20);
        body.setPadding(pad, pad, pad, pad);
        scroll.addView(body);
        Button back = button("‹ 返回");
        back.setOnClickListener(v -> finish());
        body.addView(back);
        body.addView(text("Claude · 手动导入", 24, colors.fg));
        body.addView(text("导入 Claude Code 状态行数据 · 不自动更新", 14, colors.muted));
        body.addView(text("账号未识别 · 不写入历史", 14, colors.muted));
        body.addView(text("不读取登录信息", 14, colors.muted));
        five = text("5H · —", 19, colors.fg);
        week = text("本周 · —", 19, colors.fg);
        capture = text("用量采集时间未知", 14, colors.muted);
        message = text("", 14, colors.muted);
        body.addView(five);
        body.addView(week);
        body.addView(capture);
        body.addView(message);
        Button importButton = button("导入用量文件");
        importButton.setOnClickListener(v -> pick());
        body.addView(importButton);
        Button official = button("打开 Claude 用量页");
        official.setOnClickListener(v -> openOfficial());
        body.addView(official);
        setContentView(outer);
        UiStyle.systemBars(this, ThemeColors.isDark(this));
        outer.requestApplyInsets();
        if (state != null) {
            five.setText(state.getString("five", five.getText().toString()));
            week.setText(state.getString("week", week.getText().toString()));
            capture.setText(state.getString("capture", capture.getText().toString()));
            message.setText(state.getString("message", ""));
        }
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        UiStyle.font(t);
        t.setText(UiStrings.t(this, s));
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, UiStyle.dp(this, 12), 0, UiStyle.dp(this, 12));
        return t;
    }

    private Button button(String s) {
        Button b = new Button(this);
        UiStyle.font(b);
        b.setText(UiStrings.t(this, s));
        b.setAllCaps(false);
        b.setMinHeight(UiStyle.dp(this, 48));
        b.setGravity(Gravity.CENTER);
        return b;
    }

    private void pick() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"application/json", "text/plain"});
        try {
            startActivityForResult(i, PICK);
        } catch (ActivityNotFoundException e) {
            message.setText(UiStrings.t(this, "无法打开文件选择器"));
        }
    }

    private void openOfficial() {
        try {
            startActivity(
                    new Intent(Intent.ACTION_VIEW, Uri.parse("https://claude.ai/settings/usage")));
        } catch (ActivityNotFoundException e) {
            message.setText(UiStrings.t(this, "无法打开浏览器"));
        }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != PICK || result != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        final int ticket = ++request;
        message.setText(UiStrings.t(this, "正在读取…"));
        new Thread(
                        () -> {
                            try (InputStream in = getContentResolver().openInputStream(uri);
                                    ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                                if (in == null) throw new IllegalArgumentException("unavailable");
                                byte[] b = new byte[4096];
                                int n;
                                while ((n = in.read(b)) != -1) {
                                    if (out.size() + n > MAX_BYTES)
                                        throw new IllegalArgumentException("too large");
                                    out.write(b, 0, n);
                                }
                                ClaudeStatusParser.Result parsed =
                                        ClaudeStatusParser.parse(out.toString("UTF-8"));
                                runOnUiThread(
                                        () -> {
                                            if (ticket != request || isFinishing() || isDestroyed())
                                                return;
                                            show(parsed);
                                        });
                            } catch (Exception e) {
                                runOnUiThread(
                                        () -> {
                                            if (ticket != request || isFinishing() || isDestroyed())
                                                return;
                                            message.setText(UiStrings.t(this, "文件无效或无法读取"));
                                        });
                            }
                        },
                        "claude-status-import")
                .start();
    }

    private void show(ClaudeStatusParser.Result r) {
        five.setText(window("5H", r.fiveHour));
        week.setText(window(UiStrings.t(this, "本周"), r.sevenDay));
        if (r.capturedAt.isPresent()
                && r.capturedAt.getAsLong() <= System.currentTimeMillis() + 300000L) {
            capture.setText(
                    UiStrings.t(this, "文件生成时间")
                            + " · "
                            + new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                    .format(new Date(r.capturedAt.getAsLong()))
                            + "\n"
                            + UiStrings.t(this, "用量采集时间未知"));
        } else
            capture.setText(UiStrings.t(this, r.capturedAt.isPresent() ? "文件生成时间异常" : "用量采集时间未知"));
        message.setText(UiStrings.t(this, "手动导入 · 不自动更新"));
    }

    private String window(String label, ClaudeStatusParser.Window w) {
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
                + (w.invalid ? "  ·  " + UiStrings.t(this, "部分数据无效") : "");
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        out.putString("five", five.getText().toString());
        out.putString("week", week.getText().toString());
        out.putString("capture", capture.getText().toString());
        out.putString("message", message.getText().toString());
        super.onSaveInstanceState(out);
    }

    @Override
    protected void onDestroy() {
        request++;
        super.onDestroy();
    }
}
