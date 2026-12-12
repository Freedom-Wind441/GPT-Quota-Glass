package com.shwan.quotaglass;

import android.content.res.ColorStateList;
import android.graphics.drawable.RippleDrawable;
import android.text.StaticLayout;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.shwan.quotaglass.core.QuotaSnapshot;

/** Page construction and local presentation. Navigation and lifecycle remain in the host. */
final class WizardPage {

    static void finishWizard(MainActivity activityHost) {
        if (activityHost.paging) return;
        final SwipeRoot outgoing = activityHost.screenRoot;
        if (!Vault.connected(activityHost))
            activityHost.prefs().edit().putBoolean("poll", false).apply();
        activityHost
                .prefs()
                .edit()
                .putBoolean("setup", true)
                .putBoolean("onboarding_v20", true)
                .apply();
        activityHost.wizard = false;
        activityHost.tab = 0;
        activityHost.section = Routes.ROOT;
        activityHost.sectionHistory.clear();
        activityHost.planSaved();
        activityHost.publish();
        activityHost.render();
        if (outgoing == null || !InteractionMotion.enabled()) return;
        final SwipeRoot host = activityHost.screenRoot;
        if (outgoing.getParent() instanceof ViewGroup)
            ((ViewGroup) outgoing.getParent()).removeView(outgoing);
        host.addView(outgoing, new FrameLayout.LayoutParams(-1, -1));
        activityHost.wizardExitOverlay = outgoing;
        activityHost.paging = true;
        final int generation = activityHost.renderGeneration, token = activityHost.navigationToken;
        activityHost.wizardExitStart =
                () -> {
                    if (generation != activityHost.renderGeneration
                            || token != activityHost.navigationToken
                            || activityHost.wizardExitOverlay != outgoing
                            || host != activityHost.screenRoot) return;
                    activityHost.wizardExitStart = null;
                    outgoing.setPivotX(outgoing.getWidth() - activityHost.dp(36));
                    outgoing.setPivotY(activityHost.dp(56));
                    outgoing.setBackground(activityHost.bg(activityHost.colors.background, 28));
                    outgoing.setClipToOutline(true);
                    outgoing.setElevation(activityHost.dp(10));
                    outgoing.animate()
                            .scaleX(InteractionMotion.reduced() ? 1 : .06f)
                            .scaleY(InteractionMotion.reduced() ? 1 : .06f)
                            .translationX(InteractionMotion.reduced() ? 0 : activityHost.dp(24))
                            .translationY(InteractionMotion.reduced() ? 0 : -activityHost.dp(24))
                            .alpha(0)
                            .setDuration(InteractionMotion.duration(520))
                            .setInterpolator(new PathInterpolator(.22f, .72f, .18f, 1))
                            .withEndAction(
                                    () -> {
                                        if (generation != activityHost.renderGeneration
                                                || token != activityHost.navigationToken
                                                || activityHost.wizardExitOverlay != outgoing)
                                            return;
                                        activityHost.clearWizardExit();
                                        activityHost.paging = false;
                                    })
                            .start();
                };
        outgoing.post(activityHost.wizardExitStart);
    }

    static void clearWizardExit(MainActivity activityHost) {
        if (activityHost.wizardExitOverlay == null) return;
        if (activityHost.wizardExitStart != null)
            activityHost.wizardExitOverlay.removeCallbacks(activityHost.wizardExitStart);
        activityHost.wizardExitOverlay.animate().cancel();
        if (activityHost.wizardExitOverlay.getParent() instanceof ViewGroup)
            ((ViewGroup) activityHost.wizardExitOverlay.getParent())
                    .removeView(activityHost.wizardExitOverlay);
        activityHost.wizardExitOverlay = null;
        activityHost.wizardExitStart = null;
    }

    static void renderWizard(MainActivity activityHost, LinearLayout root) {
        if (activityHost.wizardPlatformPending) {
            activityHost.page.setGravity(Gravity.CENTER);
            activityHost.page.setPadding(
                    activityHost.dp(12),
                    activityHost.dp(12),
                    activityHost.dp(12),
                    activityHost.dp(12));
            TextView heading = activityHost.text("选择你的平台", 28, activityHost.fg);
            heading.setTypeface(UiStyle.typeface(activityHost, true));
            heading.setGravity(Gravity.CENTER);
            activityHost.page.addView(heading);
            TextView hint = activityHost.text("拖动玻璃，或点按平台", 14, activityHost.muted);
            hint.setGravity(Gravity.CENTER);
            activityHost.page.addView(hint);
            PlatformPicker picker =
                    new PlatformPicker(
                            activityHost,
                            activityHost.screenRoot,
                            root,
                            activityHost.contentHost,
                            platform -> {
                                activityHost
                                        .prefs()
                                        .edit()
                                        .putString(PreferenceKeys.ACTIVE_PLATFORM, platform)
                                        .putBoolean("platform_intro_done", true)
                                        .apply();
                                activityHost.wizardPlatformPending = false;
                                activityHost.step = 0;
                                if ("gemini".equals(platform)) {
                                    activityHost.finishWizard();
                                    activityHost.launchGemini(true, false);
                                } else if ("claude".equals(platform)) {
                                    activityHost.finishWizard();
                                    activityHost.openClaude(true);
                                } else {
                                    activityHost.render();
                                    activityHost.login();
                                }
                            });
            activityHost.page.addView(
                    picker,
                    new LinearLayout.LayoutParams(
                            -1,
                            Math.max(
                                    activityHost.dp(360),
                                    activityHost.getResources().getDisplayMetrics().heightPixels
                                            - activityHost.dp(250))));
            TextView skip = activityHost.text("跳过引导", 14, activityHost.muted);
            skip.setGravity(Gravity.CENTER);
            skip.setMinHeight(activityHost.dp(48));
            UiHaptics.bind(
                    skip,
                    v -> {
                        activityHost.wizardPlatformPending = false;
                        activityHost.prefs().edit().putBoolean("platform_intro_done", true).apply();
                        activityHost.finishWizard();
                    });
            activityHost.page.addView(skip);
            return;
        }
        activityHost.page.setGravity(Gravity.CENTER);
        LinearLayout top = new LinearLayout(activityHost);
        top.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        top.setPadding(activityHost.dp(24), 0, activityHost.dp(16), 0);
        TextView skip = activityHost.text("跳过引导", 14, activityHost.muted);
        skip.setGravity(Gravity.CENTER);
        skip.setMinHeight(activityHost.dp(48));
        skip.setPadding(activityHost.dp(16), 0, activityHost.dp(16), 0);
        skip.setBackground(
                new RippleDrawable(
                        ColorStateList.valueOf(activityHost.colors.tint),
                        activityHost.bg(activityHost.colors.card, 24),
                        null));
        skip.setFocusable(true);
        UiHaptics.bind(
                skip,
                v -> {
                    if (!activityHost.paging) activityHost.finishWizard();
                });
        top.addView(skip);
        root.addView(top, 0, new LinearLayout.LayoutParams(-1, activityHost.dp(60)));
        activityHost.buildWizardPage();
        activityHost.wizardFooter = new LinearLayout(activityHost);
        activityHost.wizardFooter.setOrientation(1);
        activityHost.wizardFooter.setGravity(Gravity.CENTER);
        activityHost.wizardFooter.setPadding(
                activityHost.dp(24), activityHost.dp(12), activityHost.dp(24), activityHost.dp(12));
        root.addView(activityHost.wizardFooter, new LinearLayout.LayoutParams(-1, -2));
        activityHost.wizardDots =
                activityHost.text(
                        "",
                        10,
                        ThemeColors.blend(activityHost.colors.background, activityHost.muted, .4f));
        activityHost.wizardDots.setGravity(Gravity.CENTER);
        activityHost.wizardDots.setPadding(0, 0, 0, 0);
        activityHost.wizardDots.setIncludeFontPadding(false);
        activityHost.wizardDots.setMinHeight(activityHost.dp(24));
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(-1, -2);
        dotParams.bottomMargin = activityHost.dp(20);
        activityHost.wizardFooter.addView(activityHost.wizardDots, dotParams);
        activityHost.primary(
                activityHost.wizardFooter,
                "下一步",
                () -> {
                    if (activityHost.paging) return;
                    if (activityHost.step < 2) {
                        activityHost.step++;
                        activityHost.transition = 16;
                        activityHost.navigate();
                    } else activityHost.finishWizard();
                });
        activityHost.wizardNext = (TextView) activityHost.wizardFooter.getChildAt(1);
        activityHost.button(
                activityHost.wizardFooter,
                "上一步",
                () -> {
                    if (activityHost.paging || activityHost.step == 0) return;
                    activityHost.step--;
                    activityHost.transition = -16;
                    activityHost.navigate();
                });
        activityHost.wizardBack = (TextView) activityHost.wizardFooter.getChildAt(2);
        activityHost.updateWizardFooter();
        activityHost.h.post(() -> activityHost.requestWizardQuota(false));
    }

    static void updateWizardFooter(MainActivity activityHost) {
        activityHost.wizardDots.setText(
                (activityHost.step == 0 ? "●" : "•")
                        + "  "
                        + (activityHost.step == 1 ? "●" : "•")
                        + "  "
                        + (activityHost.step == 2 ? "●" : "•"));
        activityHost.wizardNext.setText(
                UiStrings.t(activityHost, activityHost.step == 2 ? "开始使用" : "下一步"));
        activityHost.wizardBack.setVisibility(
                activityHost.step == 0 ? View.INVISIBLE : View.VISIBLE);
        if (InteractionMotion.enabled()) {
            activityHost.wizardDots.setAlpha(.4f);
            activityHost
                    .wizardDots
                    .animate()
                    .alpha(1)
                    .setDuration(InteractionMotion.duration(140))
                    .start();
        }
    }

    static int wizardHeaderHeight(
            MainActivity activityHost, TextView view, String[] captions, int minimum) {
        int width =
                Math.max(
                        1,
                        activityHost.getResources().getDisplayMetrics().widthPixels
                                - activityHost.dp(48));
        String key =
                UiStyle.fontMode(activityHost)
                        + ":"
                        + UiStrings.english(activityHost)
                        + ":"
                        + width
                        + ":"
                        + view.getTextSize()
                        + ":"
                        + minimum
                        + ":"
                        + view.getTypeface().hashCode();
        Integer saved = activityHost.wizardHeaderHeights.get(key);
        if (saved != null) return saved;
        int height = activityHost.dp(minimum);
        for (String caption : captions) {
            CharSequence label = SystemTextMetrics.wrap(view, UiStrings.t(activityHost, caption));
            StaticLayout layout =
                    StaticLayout.Builder.obtain(label, 0, label.length(), view.getPaint(), width)
                            .setIncludePad(view.getIncludeFontPadding())
                            .setBreakStrategy(view.getBreakStrategy())
                            .setHyphenationFrequency(view.getHyphenationFrequency())
                            .setLineSpacing(
                                    view.getLineSpacingExtra(), view.getLineSpacingMultiplier())
                            .build();
            height =
                    Math.max(
                            height,
                            layout.getHeight()
                                    + view.getCompoundPaddingTop()
                                    + view.getCompoundPaddingBottom());
        }
        activityHost.wizardHeaderHeights.put(key, height);
        return height;
    }

    static void wizardLoginButton(MainActivity activityHost, LinearLayout body) {
        LinearLayout action = new GlassLayout(activityHost);
        action.setOrientation(LinearLayout.HORIZONTAL);
        action.setGravity(Gravity.CENTER);
        action.setMinimumHeight(activityHost.dp(48));
        action.setPadding(
                activityHost.dp(18), activityHost.dp(10), activityHost.dp(18), activityHost.dp(10));
        GlassMaterial.attach(action, GlassMaterial.Role.BUTTON, 28);
        ImageView icon = new ImageView(activityHost);
        icon.setImageResource(R.drawable.nav_quota);
        icon.setColorFilter(UiStyle.buttonForeground(activityHost));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams art =
                new LinearLayout.LayoutParams(activityHost.dp(22), activityHost.dp(22));
        art.setMarginEnd(activityHost.dp(10));
        action.addView(icon, art);
        TextView label =
                activityHost.text("登录 ChatGPT", 16, UiStyle.buttonForeground(activityHost));
        label.setTypeface(UiStyle.typeface(activityHost, true));
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, 0, 0, 0);
        action.addView(label, new LinearLayout.LayoutParams(-2, -2));
        action.setContentDescription(label.getText());
        action.setFocusable(true);
        action.setAccessibilityDelegate(
                new View.AccessibilityDelegate() {

                    @Override
                    public void onInitializeAccessibilityNodeInfo(
                            View view, AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(view, info);
                        info.setClassName("android.widget.Button");
                    }
                });
        UiStyle.touch(action);
        UiHaptics.bind(action, v -> activityHost.login());
        body.addView(action, new LinearLayout.LayoutParams(-1, -2));
    }

    static void buildWizardPage(MainActivity activityHost) {
        Store.frame(activityHost, () -> activityHost.buildWizardFrame());
    }

    static void buildWizardFrame(MainActivity activityHost) {
        activityHost.page.setGravity(Gravity.CENTER_VERTICAL);
        activityHost.page.setPadding(
                activityHost.dp(24), activityHost.dp(20), activityHost.dp(24), activityHost.dp(20));
        String[] names = {"连接你的额度", "多久更新一次", "放在你看得到的地方"};
        TextView heading = activityHost.text(names[activityHost.step], 28, activityHost.fg);
        heading.setTypeface(UiStyle.typeface(activityHost, true));
        heading.setMinHeight(activityHost.wizardHeaderHeight(heading, names, 48));
        heading.setGravity(Gravity.START);
        activityHost.page.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        TextView subtitle =
                activityHost.text(
                        activityHost.step == 0
                                ? "Work / Codex · 5H限额与本周限额"
                                : activityHost.step == 1
                                        ? "选择查询间隔"
                                        : activityHost.wizardSurfaceTitle(),
                        14,
                        activityHost.muted);
        subtitle.setMinHeight(
                activityHost.wizardHeaderHeight(
                        subtitle,
                        new String[] {
                            "Work / Codex · 5H限额与本周限额", "选择查询间隔", activityHost.wizardSurfaceTitle()
                        },
                        40));
        activityHost.page.addView(subtitle, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout body = activityHost.block();
        body.setGravity(Gravity.TOP);
        body.setMinimumHeight(activityHost.dp(360));
        if (activityHost.step == 0) {
            if (Vault.connected(activityHost)) {
                TextView week = activityHost.text("本周剩余额度", 15, activityHost.muted);
                week.setGravity(Gravity.CENTER);
                body.addView(week, new LinearLayout.LayoutParams(-1, -2));
                FrameLayout ringHost = new FrameLayout(activityHost);
                LinearLayout.LayoutParams ringParams =
                        new LinearLayout.LayoutParams(activityHost.dp(164), activityHost.dp(164));
                ringParams.gravity = Gravity.CENTER_HORIZONTAL;
                ringParams.topMargin = activityHost.dp(12);
                ringParams.bottomMargin = activityHost.dp(12);
                body.addView(ringHost, ringParams);
                activityHost.wizardRing = new QuotaRing(activityHost, 2, activityHost.colors);
                ringHost.addView(activityHost.wizardRing, new FrameLayout.LayoutParams(-1, -1));
                activityHost.wizardPercent =
                        activityHost.text(
                                RingPolicy.label(
                                        QuotaText.known(Store.period(activityHost, 2)),
                                        QuotaText.percent(Store.period(activityHost, 2))),
                                34,
                                activityHost.fg);
                activityHost.wizardPercent.setTypeface(UiStyle.typeface(activityHost, true));
                activityHost.wizardPercent.setGravity(Gravity.CENTER);
                activityHost.wizardPercent.setPadding(
                        activityHost.dp(12), 0, activityHost.dp(12), 0);
                activityHost.wizardPercent.setAutoSizeTextTypeUniformWithConfiguration(
                        22, 34, 1, TypedValue.COMPLEX_UNIT_SP);
                ringHost.addView(activityHost.wizardPercent, new FrameLayout.LayoutParams(-1, -1));
                activityHost.wizardRing.bindLabel(activityHost.wizardPercent);
                ringHost.setContentDescription(
                        UiStrings.t(
                                activityHost,
                                "本周剩余额度 " + Store.value(activityHost, 2) + "，点击重新查询"));
                ringHost.setFocusable(true);
                UiHaptics.bind(ringHost, v -> activityHost.requestWizardQuota(true));
                activityHost.button(body, "重新连接", () -> activityHost.login());
            } else {
                activityHost.wizardLoginButton(body);
            }
            activityHost.button(body, "支持哪些额度？", () -> activityHost.scopeInfo(), true);
            TextView support = (TextView) body.getChildAt(body.getChildCount() - 1);
            support.setTextSize(13);
            support.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams supportParams =
                    (LinearLayout.LayoutParams) support.getLayoutParams();
            supportParams.topMargin = activityHost.dp(4);
            support.setLayoutParams(supportParams);
        }
        if (activityHost.step == 1) {
            activityHost.chooseInterval(body);
            activityHost.toggle(
                    body,
                    "自动查询",
                    activityHost.prefs().getBoolean("poll", false),
                    (v, on) -> activityHost.prefs().edit().putBoolean("poll", on).apply());
        }
        if (activityHost.step == 2) {
            SettingsPages.onboarding(activityHost, body);
        }
    }

    static String wizardSurfaceTitle(MainActivity activityHost) {
        SystemSurfaceAdapter adapter = SystemSurfaces.resolve(DeviceCapabilities.current());
        if (UiStrings.english(activityHost))
            return adapter == null
                    ? "Widgets & notifications"
                    : "Widgets, notifications & " + UiStrings.t(activityHost, adapter.title());
        return adapter == null ? "桌面组件与通知栏" : "桌面组件、通知与" + adapter.title();
    }

    static void bindWizardRing(MainActivity activityHost, View v) {
        if (v instanceof QuotaRing) activityHost.wizardRing = (QuotaRing) v;
        if (v instanceof TextView
                && ((TextView) v).getTextSize() >= activityHost.dp(22)
                && v.getParent() instanceof FrameLayout) activityHost.wizardPercent = (TextView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++)
                activityHost.bindWizardRing(g.getChildAt(i));
        }
    }

    static void requestWizardQuota(MainActivity activityHost, boolean force) {
        activityHost.platforms.queryWizard(force);
    }

    static void updateWizardQuota(MainActivity activityHost) {
        activityHost.h.removeCallbacks(activityHost.deferredWizardRefresh);
        if (!activityHost.presentationActive
                || activityHost.isFinishing()
                || activityHost.isDestroyed()
                || !activityHost.wizard
                || activityHost.step != 0) return;
        if (activityHost.paging) {
            activityHost.h.postDelayed(activityHost.deferredWizardRefresh, 100);
            return;
        }
        if (activityHost.wizardRing != null) {
            activityHost.wizardRing.update(Store.period(activityHost, 2));
        }
        if (activityHost.wizardPercent != null) {
            if (activityHost.wizardRing != null)
                activityHost.wizardRing.bindLabel(activityHost.wizardPercent);
            activityHost.wizardPercent.setContentDescription(
                    UiStrings.t(
                            activityHost,
                            "本周剩余额度 "
                                    + Store.value(activityHost, 2)
                                    + (Store.snapshot(activityHost, System.currentTimeMillis())
                                                            .error
                                                    != QuotaSnapshot.Error.NONE
                                            ? "，查询失败，点击环形重试"
                                            : "")));
        }
    }
}
