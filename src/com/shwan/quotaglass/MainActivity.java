package com.shwan.quotaglass;

import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowInsets;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.BackEvent;
import android.window.OnBackAnimationCallback;
import android.window.OnBackInvokedDispatcher;

import com.shwan.quotaglass.core.ClaudeHistoryBatch;
import com.shwan.quotaglass.core.ClaudeHomeState;
import com.shwan.quotaglass.core.PlatformSelection;
import com.shwan.quotaglass.core.QuotaAnalysis;
import com.shwan.quotaglass.data.GeminiWebParser;

import java.io.File;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntConsumer;

public final class MainActivity extends Activity implements AppearanceState.Owner {

    AppearanceState appearance;

    boolean appearanceUpdatePending, appearanceNoticeShown;
    String renderedAppearanceKey, renderedStructureKey;

    final SettingsController settings = new SettingsController(this);

    boolean wizardPlatformPending;

    private final java.util.Map<String, Integer> semanticIds = new java.util.HashMap<>();

    int semanticId(String key) {
        Integer existing = semanticIds.get(key);
        if (existing != null) return existing;
        int id = android.view.View.generateViewId();
        semanticIds.put(key, id);
        return id;
    }

    String renderedPlatform = "";

    boolean isGemini() {
        return platforms.isGemini();
    }

    boolean isCodex() {
        return platforms.isCodex();
    }

    String activePlatformName() {
        return platforms.activePlatformName();
    }

    void launchGemini(boolean login, boolean history) {
        platforms.launchGemini(login, history);
    }

    void geminiOverview() {
        HomePage.geminiOverview(this);
    }

    private static final class RetainedUi {

        final AnalysisReadingState analysis;

        final ClaudeHomeState claude;

        final ClaudeHistoryBatch history;

        final boolean historyError;

        final String org, binding;

        final byte[] salt;

        final long request;

        final boolean pending;

        RetainedUi(
                AnalysisReadingState analysis,
                ClaudeHomeState claude,
                ClaudeHistoryBatch history,
                boolean historyError,
                String org,
                String binding,
                byte[] salt,
                long request,
                boolean pending) {
            this.analysis = analysis;
            this.claude = claude;
            this.history = history;
            this.historyError = historyError;
            this.org = org;
            this.binding = binding;
            this.salt = salt.clone();
            this.request = request;
            this.pending = pending;
        }
    }

    boolean isClaude() {
        return platforms.isClaude();
    }

    void showPlatformIntroAgain() {
        wizardPlatformPending = true;
    }

    void choosePlatform() {
        platforms.choosePlatform();
    }

    void openClaude(boolean login) {
        platforms.openClaude(login);
    }

    Intent claudeIntent() {
        return platforms.claudeIntent();
    }

    void manageClaude() {
        platforms.manageClaude();
    }

    void launchClaude(Intent intent) {
        platforms.launchClaude(intent);
    }

    public AppearanceState appearanceState() {
        return appearance;
    }

    void appearanceFailed() {
        if (appearanceUpdatePending) return;
        appearanceUpdatePending = true;
        h.post(
                () -> {
                    appearanceUpdatePending = false;
                    if (!presentationActive || isFinishing() || isDestroyed()) return;
                    if (!appearance.degraded()) return;
                    refreshTheme(false);
                    refreshMaterialSummary();
                    if (!appearanceNoticeShown) {
                        appearanceNoticeShown = true;
                        toast("此效果暂时使用兼容显示，原选择已保留。");
                    }
                });
    }

    void refreshMaterialSummary() {
        if (currentScroll != null) refreshAppearancePages(currentScroll, false);
    }

    void refreshAppearancePages(View view, boolean animate) {
        if (view instanceof PersonalizationPage) {
            ((PersonalizationPage) view).palette(colors, animate);
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                refreshAppearancePages(group.getChildAt(i), animate);
        }
    }

    int navigationToken;

    boolean presentationActive;

    final Runnable deviceChanged =
            () -> {
                if (presentationActive
                        && (this.wizard || this.tab == NavigationTabs.SETTINGS)
                        && !settingsStructure().equals(renderedStructureKey)) render();
            };

    final ArrayList<TextView> queryButtons = new ArrayList<>();

    Map<Integer, QuotaRing.State> refreshRings;

    final Runnable deferredQuotaRefresh = () -> refreshQuotaPresentation();

    final Runnable deferredWizardRefresh = () -> updateWizardQuota();

    void refreshQueryButtons() {
        queryButtons.removeIf(v -> !inCurrent(v));
        for (TextView v : queryButtons) {
            v.setText(UiStrings.t(this, querying ? "查询中…" : "刷新额度"));
            v.setEnabled(!querying);
        }
    }

    void collectRings(View view, Map<Integer, QuotaRing.State> values) {
        if (view instanceof QuotaRing) {
            QuotaRing ring = (QuotaRing) view;
            values.put(ring.scope, ring.visual());
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                collectRings(group.getChildAt(i), values);
        }
    }

    void refreshQuotaPresentation() {
        if (!presentationActive || isDestroyed() || isFinishing()) return;
        if (paging || previewScroll != null) {
            h.removeCallbacks(deferredQuotaRefresh);
            h.postDelayed(deferredQuotaRefresh, 100);
            return;
        }
        h.removeCallbacks(deferredQuotaRefresh);
        Store.frame(
                this,
                () -> {
                    refreshQueryButtons();
                    if (!wizard
                            && tab == NavigationTabs.SETTINGS
                            && currentScroll != null
                            && (section < 0
                                    || section == Routes.APPEARANCE
                                    || section >= Routes.WIDGET && section <= Routes.LIVE
                                    || section == Routes.DISPLAY
                                    || section == Routes.LEGACY_UPDATES
                                    || section == Routes.UPDATES)) {
                        refreshSettingsStates(currentScroll);
                        SettingsPages.refresh(currentScroll);
                        displayedVersion = Store.frameVersion(this);
                        return;
                    }
                    if (currentScroll != null) MonitorSettings.refresh(currentScroll);
                    QuotaRecordsPage.refreshClock(currentScroll);
                    QuotaAnalysisPage.refreshClock(currentScroll);
                    if (displayedVersion == Store.frameVersion(this)) return;
                    if (!wizard && tab == 1 && section < 0 && refreshRecords(currentScroll)) {
                        displayedVersion = Store.frameVersion(this);
                        return;
                    }
                    if (!wizard
                            && tab == NavigationTabs.ANALYSIS
                            && section < 0
                            && refreshAnalysis(currentScroll)) {
                        displayedVersion = Store.frameVersion(this);
                        return;
                    }
                    if (wizard) {
                        updateWizardQuota();
                        displayedVersion = Store.frameVersion(this);
                        return;
                    }
                    if (contentHost == null || currentScroll == null) {
                        render();
                        return;
                    }
                    scrollPositions.put(contentKey, currentScroll.getScrollY());
                    refreshRings = new HashMap<>();
                    collectRings(currentScroll, refreshRings);
                    ScrollView previous = currentScroll;
                    ViewTreeState retainedFocus = ViewTreeState.capture(previous);
                    ScrollView incoming;
                    try {
                        incoming = createContent();
                    } finally {
                        refreshRings = null;
                    }
                    contentHost.addView(incoming, new FrameLayout.LayoutParams(-1, -1));
                    currentScroll = incoming;
                    page = ((ChromeScrollView) incoming).content();
                    contentHost.removeView(previous);
                    incoming.post(() -> retainedFocus.restore(incoming));
                    displayedVersion = Store.frameVersion(this);
                    pruneTracked();
                    refreshQueryButtons();
                    contentHost.invalidate();
                });
    }

    SharedPreferences prefs() {
        return Store.p(this);
    }

    Context uiContext() {
        return this;
    }

    void chooseInline(LinearLayout parent, String[] options, int selected, IntConsumer change) {
        PageUi.chooseInline(this, parent, options, selected, change);
    }

    void publish() {
        Surfaces.refresh(this);
    }

    void planSaved() {
        ScheduleReceiver.plan(this);
        GeminiRefresh.plan(this);
        if (presentationActive && !wizard) ScheduleReceiver.resume(this, false);
    }

    void group(String name, String help) {
        PageUi.group(this, name, help);
    }

    final SpringMotion navigationMotion = new SpringMotion();

    void settleNavigation() {
        navigationToken++;
        navigationMotion.cancel();
        clearWizardExit();
        if (currentScroll == null || contentHost == null) return;
        if (!paging && previewScroll == null && currentScroll.getTranslationX() == 0) return;
        renderGeneration++;
        for (int i = contentHost.getChildCount() - 1; i >= 0; i--) {
            View v = contentHost.getChildAt(i);
            v.animate().cancel();
            if (v != currentScroll) contentHost.removeView(v);
        }
        currentScroll.setTranslationX(0);
        currentScroll.setAlpha(1);
        ((ChromeScrollView) currentScroll).blockTransitionInput(false);
        previewScroll = null;
        paging = false;
        pruneTracked();
        if (navigationDock != null) navigationDock.select(tab);
    }

    void switchTab(int index) {
        settleNavigation();
        if (index == tab && section < 0) {
            QuotaAnalysisPage.activateAccount(currentScroll);
            if (navigationDock != null) navigationDock.select(tab);
            return;
        }
        lastTab = tab;
        transition = index > tab ? 16 : -16;
        tab = index;
        section = Routes.ROOT;
        sectionHistory.clear();
        navigate();
    }

    void sharedSelection() {
        PageUi.sharedSelection(this);
    }

    String enabledSummary(String key) {
        return PageUi.enabledSummary(this, key);
    }

    void surfacePermission() {
        PageUi.surfacePermission(this);
    }

    void remindersPage() {
        PageUi.remindersPage(this);
    }

    BackdropContent contentHost;

    boolean paging;

    SwipeRoot screenRoot;

    GlassDock navigationDock;

    boolean renderedWizard;

    ScrollView previewScroll;

    int previewDirection, previewTarget, sectionScope = 1;

    boolean recordsSeven;

    long recordsTodayAt = -1, recordsSevenAt = -1;

    AnalysisReadingState analysisReading = new AnalysisReadingState();

    int analysisDays = 7, analysisWindow, analysisVisibleCycles = 6;

    boolean analysisReview;

    long analysisSelectedAt = -1;

    long analysisEndDay = QuotaAnalysis.LATEST;

    int analysisMode = 1, planWindow, planDimension;
    int accountSection = 1, activityMetric, activityDimension, activityDays = 7;

    ArrayList<Integer> sectionHistory = new ArrayList<>();

    QuotaRing wizardRing;

    TextView wizardPercent;

    String wizardQueriedSession;

    boolean wizardQueryRunning;

    int renderGeneration;

    Map<String, Integer> scrollPositions = new HashMap<>();

    String contentKey = "";

    LinearLayout wizardFooter;

    SwipeRoot wizardExitOverlay;

    Runnable wizardExitStart;

    TextView wizardDots, wizardNext, wizardBack;

    Backup backup;

    LinearLayout page;

    ScrollView currentScroll;

    boolean dark, querying, wizard;
    int step, tab, section = Routes.ROOT, fg, muted, card, accent;

    ThemeColors colors;

    int lastTab = 0;

    int transition = 0;

    Handler h = new Handler(Looper.getMainLooper());

    final Map<TextView, Integer> freshTexts = new HashMap<>(), resetTexts = new HashMap<>();

    long displayedVersion;

    final Runnable tick =
            new Runnable() {

                public void run() {
                    if (!wizard
                            && !paging
                            && previewScroll == null
                            && platforms.refreshSurfaceClock()) render();
                    Store.frame(
                            MainActivity.this,
                            () -> {
                                if (!wizard
                                        && displayedVersion != QueryState.version(MainActivity.this)
                                        && !paging) {
                                    refreshQuotaPresentation();
                                    return;
                                }
                                if (!wizard && !querying && previewScroll == null && !paging) {
                                    for (Map.Entry<TextView, Integer> e : freshTexts.entrySet())
                                        e.getKey()
                                                .setText(
                                                        UiStrings.t(
                                                                MainActivity.this,
                                                                Store.freshness(
                                                                        MainActivity.this,
                                                                        e.getValue())));
                                    for (Map.Entry<TextView, Integer> e : resetTexts.entrySet())
                                        e.getKey()
                                                .setText(
                                                        UiStrings.t(
                                                                MainActivity.this,
                                                                Store.reset(
                                                                        MainActivity.this,
                                                                        e.getValue())));
                                }
                            });
                    if (!wizard
                            && !querying
                            && previewScroll == null
                            && !paging
                            && currentScroll != null) MonitorSettings.refresh(currentScroll);
                    if (!wizard && previewScroll == null && !paging) {
                        QuotaRecordsPage.refreshClock(currentScroll);
                        QuotaAnalysisPage.refreshClock(currentScroll);
                    }
                    h.postDelayed(this, 30000);
                }
            };

    int dp(int n) {
        return PageUi.dp(this, n);
    }

    TextView text(String s, int size, int color) {
        return PageUi.text(this, s, size, color);
    }

    TextView glassText(String s, int size, int color) {
        return PageUi.glassText(this, s, size, color);
    }

    TextView styledText(TextView t, String s, int size, int color) {
        return PageUi.styledText(this, t, s, size, color);
    }

    GradientDrawable bg(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    LinearLayout block() {
        return PageUi.block(this);
    }

    void divider(LinearLayout b) {
        PageUi.divider(this, b);
    }

    void button(LinearLayout b, String label, Runnable task) {
        PageUi.button(this, b, label, task);
    }

    void button(LinearLayout b, String label, Runnable task, boolean plain) {
        PageUi.button(this, b, label, task, plain);
    }

    void primary(LinearLayout b, String label, Runnable task) {
        PageUi.primary(this, b, label, task);
    }

    void homePrimary(LinearLayout b, String label, Runnable task) {
        PageUi.homePrimary(this, b, label, task);
    }

    Drawable rowBackground(ThemeColors palette, boolean compact) {
        Drawable ripple =
                new RippleDrawable(ColorStateList.valueOf(palette.tint), null, bg(0xffffffff, 12));
        // Reserve proportional room for the 1.012 press, even when large text makes the row tall.
        return compact ? new InsetDrawable(ripple, .01f, .01f, .01f, .01f) : ripple;
    }

    void row(LinearLayout b, String label, String value, Runnable task) {
        PageUi.row(this, b, label, value, task);
    }

    void settingsRow(String label, String key, Runnable task) {
        PageUi.settingsRow(this, label, key, task);
    }

    void row(LinearLayout b, String label, String value, Runnable task, String stateKey) {
        PageUi.row(this, b, label, value, task, stateKey);
    }

    void toggle(
            LinearLayout b,
            String label,
            boolean checked,
            CompoundButton.OnCheckedChangeListener listener) {
        PageUi.toggle(this, b, label, checked, listener);
    }

    AlertDialog.Builder dialogBuilder() {
        return PageUi.dialogBuilder(this);
    }

    void info(String title, String message) {
        PageUi.info(this, title, message);
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(UiStrings.localized(base));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onCreate(Bundle state) {
        super.onCreate(state);
        Object retainedReading = getLastNonConfigurationInstance();
        if (retainedReading instanceof RetainedUi) {
            RetainedUi r = (RetainedUi) retainedReading;
            analysisReading = r.analysis;
            platforms.claudeHome = r.claude;
            platforms.claudeHistory = r.history;
            platforms.claudeHistoryError = r.historyError;
            platforms.claudeOrgId = r.org;
            platforms.claudeBinding = r.binding;
            platforms.claudeSalt = r.salt.clone();
            platforms.claudeRequestGeneration = r.request;
            platforms.claudePending = r.pending;
        } else {
            new SecureRandom().nextBytes(platforms.claudeSalt);
            if (retainedReading instanceof AnalysisReadingState)
                analysisReading = (AnalysisReadingState) retainedReading;
        }
        if (!(retainedReading instanceof RetainedUi) && state != null) {
            byte[] savedSalt = state.getByteArray("claude_fence_salt");
            long savedRequest = state.getLong("claude_request_generation", 0);
            if (savedSalt != null && savedSalt.length == 32 && savedRequest > 0) {
                platforms.claudeSalt = savedSalt.clone();
                platforms.claudeRequestGeneration = savedRequest;
                platforms.claudePending = state.getBoolean("claude_pending", false);
            }
        }
        DeviceCapabilities.start();
        AppearancePreferences.initialize(prefs());
        InteractionMotion.sync(this);
        appearance = new AppearanceState(prefs(), () -> appearanceFailed());
        getWindow().setDecorFitsSystemWindows(false);
        querying = UiQueryTask.running;
        wizard = !prefs().getBoolean("onboarding_v20", false);
        wizardPlatformPending = wizard && !prefs().getBoolean("platform_intro_done", false);
        platforms.geminiReading = GeminiStore.published(this);
        if (state != null) {
            platforms.geminiRequestGeneration = state.getLong("gemini_request_generation", 0);
            platforms.geminiPending = state.getBoolean("gemini_pending", false);
            if (platforms.geminiReading == null
                    && !new File(getNoBackupFilesDir(), "gemini-current-v1.json").exists())
                platforms.geminiReading =
                        GeminiWebParser.restore(state.getString("gemini_reading", ""));
            platforms.geminiFailure = state.getString("gemini_failure");
            wizard = state.getBoolean("wizard", wizard);
            wizardPlatformPending =
                    state.getBoolean("wizardPlatformPending", wizardPlatformPending);
            step = Math.max(0, Math.min(2, state.getInt("step")));
            tab = NavigationTabs.restore(state.getString("tabIdentity"), state.getInt("tab", 0));
            analysisDays = state.getInt("analysisDays", 7) == 30 ? 30 : 7;
            analysisReview = state.getBoolean("analysisReview", false);
            analysisWindow = Math.max(0, Math.min(1, state.getInt("analysisWindow", 0)));
            analysisSelectedAt = state.getLong("analysisSelectedAt", -1);
            analysisEndDay = state.getLong("analysisEndDay", QuotaAnalysis.LATEST);
            analysisMode = Math.max(0, Math.min(1, state.getInt("analysisMode", 1)));
            accountSection = Math.max(0, Math.min(1, state.getInt("accountSection", 1)));
            activityMetric = Math.max(0, Math.min(3, state.getInt("activityMetric", 0)));
            activityDimension = Math.max(0, Math.min(3, state.getInt("activityDimension", 0)));
            activityDays = state.getInt("activityDays", 7) == 30 ? 30 : 7;
            planWindow = Math.max(0, Math.min(1, state.getInt("planWindow", 0)));
            planDimension = Math.max(0, Math.min(3, state.getInt("planDimension", 0)));
            analysisVisibleCycles =
                    Math.max(6, Math.min(500, state.getInt("analysisVisibleCycles", 6)));
            recordsSeven = state.getBoolean("recordsSeven", false);
            recordsTodayAt = state.getLong("recordsTodayAt", -1);
            recordsSevenAt = state.getLong("recordsSevenAt", -1);
            section = state.getInt("section", -1);
            sectionScope = state.getInt("sectionScope", 1);
            ArrayList<Integer> history = state.getIntegerArrayList("sectionHistory");
            if (history != null) sectionHistory = history;
        }
        if (Build.VERSION.SDK_INT >= 34)
            getOnBackInvokedDispatcher()
                    .registerOnBackInvokedCallback(
                            OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                            new OnBackAnimationCallback() {

                                public void onBackStarted(BackEvent e) {}

                                public void onBackProgressed(BackEvent e) {
                                    if (!paging && (section >= 0 || wizard && step > 0))
                                        gestureDrag(
                                                e.getProgress()
                                                        * Math.max(1, contentHost.getWidth()));
                                }

                                public void onBackCancelled() {
                                    if (previewScroll != null) swipeRelease(0, 0, true);
                                }

                                public void onBackInvoked() {
                                    if (previewScroll != null)
                                        swipeRelease(contentHost.getWidth(), 0, false);
                                    else navigateBack();
                                }
                            });
        else if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher()
                    .registerOnBackInvokedCallback(
                            OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> navigateBack());
        if (state != null) {
            Bundle positions = state.getBundle("scrollPositions");
            if (positions != null)
                for (String k : positions.keySet()) {
                    String restored =
                            state.getString("tabIdentity") == null && k.startsWith("tab2section")
                                    ? "tab3" + k.substring(4)
                                    : k;
                    scrollPositions.put(restored, positions.getInt(k));
                }
        }
        platforms.restoreSessions(state);
        handleLiveIntent(getIntent());
        render();
    }

    void handleLiveIntent(Intent intent) {
        if (intent != null
                && intent.getAction() != null
                && intent.getAction().startsWith("com.shwan.quotaglass.")
                && !InternalNavigation.accepts(this, intent)) return;
        if (platforms.openSurface(intent)) return;
        if (intent != null && "com.shwan.quotaglass.CLAUDE_RECORDS".equals(intent.getAction())) {
            prefs().edit().putString(PreferenceKeys.ACTIVE_PLATFORM, "claude").apply();
            wizard = false;
            tab = NavigationTabs.RECORDS;
            section = Routes.ROOT;
            sectionHistory.clear();
            intent.setAction(null);
            h.post(() -> openClaude(false));
            return;
        }
        boolean codexIntent =
                intent != null
                        && ("com.shwan.quotaglass.CONSUMPTION_RECORDS".equals(intent.getAction())
                                || "com.shwan.quotaglass.LIVE_QUOTA".equals(intent.getAction()));
        if (codexIntent) {
            String selected =
                    PlatformSelection.forCodexNotification(
                            prefs().getString(PreferenceKeys.ACTIVE_PLATFORM, null), true);
            prefs().edit().putString(PreferenceKeys.ACTIVE_PLATFORM, selected).apply();
        }
        if (intent != null
                && "com.shwan.quotaglass.CONSUMPTION_RECORDS".equals(intent.getAction())) {
            wizard = false;
            tab = 1;
            section = Routes.ROOT;
            recordsSeven = false;
            sectionHistory.clear();
            intent.setAction(null);
            return;
        }
        if (intent != null && "com.shwan.quotaglass.LIVE_QUOTA".equals(intent.getAction())) {
            wizard = false;
            tab = 0;
            section = Routes.QUOTA_DETAIL;
            sectionScope = Math.max(0, Math.min(3, intent.getIntExtra("live_scope", 1)));
            sectionHistory.clear();
            intent.setAction(null);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLiveIntent(intent);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean geminiUpdated = platforms.refreshPublished();
        AnalysisSession.get(this);
        QuotaAnalysisPage.refreshClock(currentScroll);
        presentationActive = true;
        DeviceCapabilities.observe(deviceChanged);
        UiQueryTask.attach(this);
        Backup.consume(this);
        int previousMotion = InteractionMotion.mode();
        InteractionMotion.sync(this);
        if (previousMotion != InteractionMotion.mode()) InteractionMotion.finishTree(screenRoot);
        int previousAppearanceEpoch = appearance.epoch;
        appearance.refresh(true);
        h.removeCallbacks(tick);
        h.postDelayed(tick, 30000);
        if (!wizard) ScheduleReceiver.resume(this);
        if (!geminiUpdated
                && !wizard
                && currentScroll != null
                && settingsStructure().equals(renderedStructureKey)) {
            if (!settingsAppearance().equals(renderedAppearanceKey)
                    || previousAppearanceEpoch != appearance.epoch) refreshTheme(false);
            refreshQuotaPresentation();
        } else render();
        if (colorSession != null) applyThemePalette(new ThemeColors(colorSession.selected, dark));
        refreshAppearancePages(currentScroll, false);
        SettingsPages.refresh(currentScroll);
        Surfaces.refresh(this);
        QuotaAnalysisPage.activateAccount(currentScroll);
    }

    @Override
    protected void onStop() {
        if (themeAnimator != null) {
            themeAnimator.end();
            themeAnimator = null;
        }
        super.onStop();
    }

    @Override
    public Object onRetainNonConfigurationInstance() {
        return new RetainedUi(
                analysisReading,
                platforms.claudeHome,
                platforms.claudeHistory,
                platforms.claudeHistoryError,
                platforms.claudeOrgId,
                platforms.claudeBinding,
                platforms.claudeSalt,
                platforms.claudeRequestGeneration,
                platforms.claudePending);
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        if (themeAnimator != null) themeAnimator.cancel();
        if (colorPanel != null) colorPanel.dismiss();
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        UiPreferences.publish(this);
        ScheduleReceiver.pause();
        presentationActive = false;
        AnalysisSession.get(this).stopDaily();
        AnalysisSession.get(this).stopPlan();
        DeviceCapabilities.remove(deviceChanged);
        settleNavigation();
        PressMotion.resetTree(screenRoot);
        InteractionMotion.finishTree(screenRoot);
        GlassTouch.cancelRoot(screenRoot);
        h.removeCallbacks(deferredWizardRefresh);
        h.removeCallbacks(deferredQuotaRefresh);
        UiQueryTask.detach(this);
        super.onPause();
        h.removeCallbacks(tick);
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        platforms.saveSessions(b);
        if (currentScroll != null) scrollPositions.put(contentKey, currentScroll.getScrollY());
        Bundle positions = new Bundle();
        for (String k : scrollPositions.keySet()) positions.putInt(k, scrollPositions.get(k));
        b.putBundle("scrollPositions", positions);
        // Request correlation is non-secret; cookies/tokens are never saved in this Bundle.
        b.putByteArray("claude_fence_salt", platforms.claudeSalt);
        b.putLong("claude_request_generation", platforms.claudeRequestGeneration);
        b.putBoolean("claude_pending", platforms.claudePending);
        b.putLong("gemini_request_generation", platforms.geminiRequestGeneration);
        b.putBoolean("gemini_pending", platforms.geminiPending);
        if (platforms.geminiReading != null)
            b.putString("gemini_reading", GeminiWebParser.save(platforms.geminiReading));
        b.putString("gemini_failure", platforms.geminiFailure);
        b.putBoolean("wizard", wizard);
        b.putBoolean("wizardPlatformPending", wizardPlatformPending);
        b.putInt("step", step);
        b.putInt("tab", tab);
        b.putString("tabIdentity", NavigationTabs.key(tab));
        b.putInt("analysisDays", analysisDays);
        b.putBoolean("analysisReview", analysisReview);
        b.putInt("analysisWindow", analysisWindow);
        b.putLong("analysisSelectedAt", analysisSelectedAt);
        b.putLong("analysisEndDay", analysisEndDay);
        b.putInt("analysisMode", analysisMode);
        b.putInt("accountSection", accountSection);
        b.putInt("activityMetric", activityMetric);
        b.putInt("activityDimension", activityDimension);
        b.putInt("activityDays", activityDays);
        b.putInt("planWindow", planWindow);
        b.putInt("planDimension", planDimension);
        b.putInt("analysisVisibleCycles", analysisVisibleCycles);
        b.putBoolean("recordsSeven", recordsSeven);
        b.putLong("recordsTodayAt", recordsTodayAt);
        b.putLong("recordsSevenAt", recordsSevenAt);
        b.putInt("section", section);
        b.putInt("sectionScope", sectionScope);
        b.putIntegerArrayList("sectionHistory", sectionHistory);
        super.onSaveInstanceState(b);
    }

    @Override
    public void onBackPressed() {
        navigateBack();
    }

    void navigateBack() {
        settleNavigation();
        if (getWindow().getDecorView().getRootWindowInsets() != null
                && getWindow()
                        .getDecorView()
                        .getRootWindowInsets()
                        .isVisible(WindowInsets.Type.ime())) {
            getSystemService(InputMethodManager.class)
                    .hideSoftInputFromWindow(getWindow().getDecorView().getWindowToken(), 0);
            return;
        }
        backCommitted();
    }

    void backCommitted() {
        if (wizard && step > 0) {
            step--;
            transition = -16;
            navigate();
        } else if (section >= 0) {
            section = popParent();
            transition = -16;
            navigate();
        } else if (tab != 0) {
            lastTab = tab;
            tab = 0;
            transition = -16;
            navigate();
        } else finish();
    }

    int parentSection() {
        return sectionHistory.isEmpty() ? -1 : sectionHistory.get(sectionHistory.size() - 1);
    }

    int popParent() {
        return sectionHistory.isEmpty() ? -1 : sectionHistory.remove(sectionHistory.size() - 1);
    }

    void openSection(int target) {
        if (target == 13) target = 8;
        if ((target >= 5 && target <= 7 || target >= 1000) && !AppFeatures.allowed(target)) return;
        if (target == section) return;
        settleNavigation();
        sectionHistory.add(section);
        section = target;
        transition = 16;
        navigate();
    }

    String navigationKey() {
        return wizard
                ? "wizard" + step
                : "tab" + tab + "section" + section + "scope" + sectionScope;
    }

    boolean inCurrent(View v) {
        for (ViewParent p = v.getParent(); p != null; p = p.getParent())
            if (p == currentScroll) return true;
        return false;
    }

    void pruneTracked() {
        freshTexts.entrySet().removeIf(e -> !inCurrent(e.getKey()));
        resetTexts.entrySet().removeIf(e -> !inCurrent(e.getKey()));
        queryButtons.removeIf(v -> !inCurrent(v));
        wizardRing = null;
        wizardPercent = null;
        if (wizard && step == 0 && currentScroll != null) bindWizardRing(currentScroll);
    }

    String backLabel() {
        int parent = parentSection();
        return parent < 0
                ? NavigationTabs.TITLES[tab]
                : parent == 4 ? Store.shortTitle(this, sectionScope) : SettingsRoutes.title(parent);
    }

    void reserveWidgetViewport(ScrollView scroll) {
        if (wizard) return;
        // Full-height scene behind Dock; only the scrollable content has a safe end inset.
        int dockHeight = getResources().getConfiguration().fontScale > 1.3f ? 80 : 68;
        if (navigationDock != null && navigationDock.getHeight() > 0)
            dockHeight =
                    Math.max(
                            dockHeight,
                            Math.round(
                                    navigationDock.getHeight()
                                            / getResources().getDisplayMetrics().density));
        FrameLayout.LayoutParams viewport = new FrameLayout.LayoutParams(-1, -1);
        viewport.bottomMargin = 0;
        scroll.setLayoutParams(viewport);
        scroll.setClipToPadding(false);
        ((ChromeScrollView) scroll).contentInsets(dp(24), dp(20), dp(24), dp(dockHeight + 36));
    }

    ScrollView createContent() {
        LinearLayout previous = page;
        ScrollView scroll = new ChromeScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        page = new LinearLayout(this);
        page.setOrientation(1);
        ((ChromeScrollView) scroll).attachContent(page);
        if (wizard) buildWizardPage();
        else buildMainPage();
        reserveWidgetViewport(scroll);
        page = previous;
        int y = wizard ? 0 : scrollPositions.getOrDefault(navigationKey(), 0);
        scroll.post(() -> scroll.scrollTo(0, AnalysisReadingState.position(scroll, y)));
        return scroll;
    }

    void clearPreview() {
        if (previewScroll != null) {
            previewScroll.animate().cancel();
            contentHost.removeView(previewScroll);
            previewScroll = null;
        }
    }

    void gestureDrag(float dx) {
        if (paging) return;
        int direction = dx < 0 ? 1 : -1;
        int target = wizard ? step + direction : section >= 0 ? parentSection() : tab + direction;
        boolean valid =
                wizard
                        ? target >= 0 && target < 3
                        : section >= 0 ? dx > 0 : target >= 0 && target < NavigationTabs.COUNT;
        if (!valid) {
            clearPreview();
            currentScroll.setTranslationX(dx * .2f);
            return;
        }
        if (previewScroll == null || previewDirection != direction || previewTarget != target) {
            clearPreview();
            scrollPositions.put(contentKey, currentScroll.getScrollY());
            int savedStep = step, savedTab = tab, savedSection = section;
            if (wizard) step = target;
            else if (section >= 0) section = target;
            else tab = target;
            boolean parentPreview = !wizard && savedSection >= 0;
            Integer popped =
                    parentPreview && !sectionHistory.isEmpty()
                            ? sectionHistory.remove(sectionHistory.size() - 1)
                            : null;
            previewScroll = createContent();
            if (popped != null) sectionHistory.add(popped);
            step = savedStep;
            tab = savedTab;
            section = savedSection;
            previewDirection = direction;
            previewTarget = target;
            contentHost.addView(
                    previewScroll,
                    0,
                    previewScroll.getLayoutParams() == null
                            ? new FrameLayout.LayoutParams(-1, -1)
                            : previewScroll.getLayoutParams());
        }
        float w = contentHost.getWidth();
        float move = Math.max(-w, Math.min(w, dx));
        currentScroll.setTranslationX(move);
        previewScroll.setTranslationX(move + direction * w);
        if (navigationDock != null && section < 0 && !wizard)
            navigationDock.preview(tab - move / Math.max(1, w));
    }

    void swipeRelease(float dx, float velocity, boolean canceled) {
        boolean valid = previewScroll != null;
        float width = Math.max(1, contentHost.getWidth());
        if (SwipePolicy.advance(
                dx, velocity, width, getResources().getDisplayMetrics().density, valid, canceled)) {
            int direction = previewDirection, target = previewTarget;
            ScrollView incoming = previewScroll;
            previewScroll = null;
            if (wizard) step = target;
            else if (section >= 0) {
                section = popParent();
            } else {
                lastTab = tab;
                tab = target;
            }
            slideTo(incoming, direction, velocity);
        } else {
            final ScrollView outgoing = currentScroll, neighbor = previewScroll;
            previewScroll = null;
            paging = true;
            final int token = ++navigationToken;
            Runnable end =
                    () -> {
                        if (token != navigationToken) return;
                        if (neighbor != null) contentHost.removeView(neighbor);
                        pruneTracked();
                        paging = false;
                        QuotaAnalysisPage.activateAccount(currentScroll);
                    };
            float releaseVelocity = canceled ? 0 : velocity * (valid ? 1 : .2f);
            if (InteractionMotion.enabled() && !InteractionMotion.reduced()) {
                springPages(outgoing, neighbor, previewDirection, width, releaseVelocity, end);
            } else {
                outgoing.setTranslationX(0);
                end.run();
            }
            if (navigationDock != null)
                navigationDock.select(tab, valid ? -releaseVelocity / width : 0);
        }
    }

    private void springPages(
            ScrollView primary,
            ScrollView companion,
            int companionDirection,
            float width,
            float velocity,
            Runnable end) {
        float start = primary.getTranslationX() / width;
        boolean positive = companion == null ? start > 0 : companionDirection < 0;
        navigationMotion.start(
                start,
                0,
                velocity / width,
                0,
                0,
                0,
                .38f,
                1f,
                (x, y) -> {
                    // Keep the viewport covered even if a late fling crosses the target.
                    float translation =
                            Math.max(positive ? 0 : -1, Math.min(positive ? 1 : 0, x)) * width;
                    primary.setTranslationX(translation);
                    if (companion != null)
                        companion.setTranslationX(translation + companionDirection * width);
                },
                end);
    }

    void slideTo(ScrollView incoming, int direction, float velocity) {
        AnalysisSession.get(this).stopDaily();
        AnalysisSession.get(this).stopPlan();
        final int generation = renderGeneration;
        final BackdropContent host = contentHost;
        final ScrollView outgoing = currentScroll;
        ((ChromeScrollView) outgoing).blockTransitionInput(true);
        ((ChromeScrollView) incoming).blockTransitionInput(true);
        currentScroll = incoming;
        contentKey = navigationKey();
        page = ((ChromeScrollView) incoming).content();
        paging = true;
        int width = Math.max(1, contentHost.getWidth());
        if (navigationDock != null) {
            if (velocity != 0) navigationDock.select(tab, -velocity / width);
            else navigationDock.select(tab);
        }
        Runnable end =
                () -> {
                    if (generation != renderGeneration) return;
                    incoming.setTranslationX(0);
                    incoming.setAlpha(1);
                    ((ChromeScrollView) incoming).blockTransitionInput(false);
                    outgoing.animate().cancel();
                    host.removeView(outgoing);
                    pruneTracked();
                    paging = false;
                    QuotaAnalysisPage.activateAccount(currentScroll);
                    host.invalidate();
                    if (wizard && wizardFooter != null) {
                        updateWizardFooter();
                        if (step == 0) {
                            bindWizardRing(currentScroll);
                            requestWizardQuota(false);
                        }
                    }
                };
        if (!InteractionMotion.enabled()) {
            incoming.setTranslationX(0);
            end.run();
            return;
        }
        if (InteractionMotion.reduced()) {
            incoming.setTranslationX(0);
            outgoing.setTranslationX(0);
            incoming.setAlpha(0);
            TimeInterpolator fade = new AccelerateDecelerateInterpolator();
            incoming.animate()
                    .alpha(1)
                    .setDuration(140)
                    .setInterpolator(fade)
                    .withEndAction(end)
                    .start();
            outgoing.animate().alpha(0).setDuration(140).setInterpolator(fade).start();
            return;
        }
        springPages(incoming, outgoing, -direction, width, velocity, end);
    }

    void navigate() {
        if (paging) return;
        paging = true;
        if (navigationDock != null) navigationDock.select(tab);
        if (renderedWizard != wizard) {
            render();
            return;
        }
        clearPreview();
        scrollPositions.put(contentKey, currentScroll.getScrollY());
        int direction = Integer.signum(transition);
        transition = 0;
        if (direction == 0) direction = 1;
        final int dir = direction;
        ScrollView incoming = createContent();
        contentHost.addView(
                incoming,
                0,
                incoming.getLayoutParams() == null
                        ? new FrameLayout.LayoutParams(-1, -1)
                        : incoming.getLayoutParams());
        incoming.setTranslationX(dir * Math.max(1, contentHost.getWidth()));
        navigationToken++;
        slideTo(incoming, dir, 0);
    }

    void render() {
        Store.frame(this, () -> renderFrame());
    }

    void renderFrame() {
        if (appearance != null) appearance.refresh(false);
        if (screenRoot != null && !wizard && !renderedWizard && navigationDock != null) {
            settleNavigation();
            clearPreview();
            navigationToken++;
            renderGeneration++;
            scrollPositions.put(contentKey, currentScroll.getScrollY());
            ViewTreeState saved =
                    contentKey.equals(navigationKey())
                                    && renderedPlatform.equals(platforms.definition().id)
                            ? ViewTreeState.capture(currentScroll)
                            : null;
            refreshTheme(false);
            freshTexts.clear();
            resetTexts.clear();
            queryButtons.clear();
            ScrollView previous = currentScroll, incoming = createContent();
            contentHost.addView(incoming, new FrameLayout.LayoutParams(-1, -1));
            currentScroll = incoming;
            page = ((ChromeScrollView) incoming).content();
            contentHost.removeView(previous);
            contentKey = navigationKey();
            renderedPlatform = platforms.definition().id;
            navigationDock.select(tab);
            navigationDock.currentTabPage(section < 0);
            lastTab = tab;
            paging = false;
            displayedVersion = Store.frameVersion(this);
            renderedAppearanceKey = settingsAppearance();
            renderedStructureKey = settingsStructure();
            if (saved != null) incoming.post(() -> saved.restore(incoming));
            pruneTracked();
            return;
        }
        displayedVersion = Store.frameVersion(this);
        clearWizardExit();
        navigationMotion.cancel();
        if (themeAnimator != null) {
            themeAnimator.cancel();
            themeAnimator = null;
        }
        navigationToken++;
        renderGeneration++;
        if (contentHost != null)
            for (int i = 0; i < contentHost.getChildCount(); i++)
                contentHost.getChildAt(i).animate().cancel();
        clearPreview();
        if (currentScroll != null) scrollPositions.put(contentKey, currentScroll.getScrollY());
        contentKey = navigationKey();
        paging = false;
        wizardFooter = null;
        wizardDots = wizardNext = wizardBack = null;
        wizardRing = null;
        wizardPercent = null;
        h.removeCallbacks(deferredWizardRefresh);
        navigationDock = null;
        renderedWizard = wizard;
        freshTexts.clear();
        resetTexts.clear();
        queryButtons.clear();
        int y = wizard ? 0 : scrollPositions.getOrDefault(contentKey, 0);
        colors = new ThemeColors(uiContext());
        dark = ThemeColors.isDark(uiContext());
        renderedAppearanceKey = settingsAppearance();
        renderedStructureKey = settingsStructure();
        fg = colors.fg;
        muted = colors.muted;
        card = colors.card;
        accent = colors.accent;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(1);
        root.setBackgroundColor(colors.background);
        ScrollView scroll = new ChromeScrollView(this);
        contentHost = new BackdropContent(this, colors.background);
        boolean platformIntro = wizard && wizardPlatformPending;
        View insetTarget = platformIntro ? contentHost : root;
        root.setOnApplyWindowInsetsListener(
                (v, i) -> {
                    int types = WindowInsets.Type.systemBars();
                    if (platformIntro) types |= WindowInsets.Type.displayCutout();
                    Insets b = i.getInsets(types);
                    insetTarget.setPadding(b.left, b.top, b.right, b.bottom);
                    return i;
                });
        currentScroll = scroll;
        scroll.setFillViewport(true);
        contentHost.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        root.addView(contentHost, new LinearLayout.LayoutParams(-1, 0, 1));
        page = new LinearLayout(this);
        page.setOrientation(1);
        page.setPadding(dp(24), dp(20), dp(24), dp(24));
        if (wizard) page.setGravity(Gravity.CENTER);
        ((ChromeScrollView) scroll).attachContent(page);
        scroll.post(() -> scroll.scrollTo(0, AnalysisReadingState.position(scroll, y)));
        SwipeRoot touchRoot =
                new SwipeRoot(
                        this,
                        new SwipeRoot.Listener() {

                            public boolean enabled() {
                                return !paging;
                            }

                            public void drag(float dx) {
                                gestureDrag(dx);
                            }

                            public void release(float dx, float velocity, boolean canceled) {
                                swipeRelease(dx, velocity, canceled);
                            }
                        });
        screenRoot = touchRoot;
        touchRoot.addView(root, new FrameLayout.LayoutParams(-1, -1));
        setContentView(touchRoot);
        root.requestApplyInsets();
        UiStyle.systemBars(this, dark);
        if (wizard) {
            renderWizard(root);
            return;
        }
        buildMainPage();
        renderedPlatform = platforms.definition().id;
        GlassDock dock =
                new GlassDock(uiContext(), contentHost, tab, tab, index -> switchTab(index));
        dock.currentTabPage(section < 0);
        lastTab = tab;
        navigationDock = dock;
        root.removeView(contentHost);
        FrameLayout layer = new FrameLayout(this);
        scroll.setPadding(0, 0, 0, 0);
        scroll.setClipToPadding(false);
        layer.addView(contentHost, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams floating =
                new FrameLayout.LayoutParams(
                        Math.min(dp(328), getResources().getDisplayMetrics().widthPixels - dp(40)),
                        -2,
                        Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        floating.setMargins(0, 0, 0, dp(12));
        FrameLayout dockLayer = new FrameLayout(this);
        boolean liquidDock = UiStyle.mode(uiContext()) == 0;
        dockLayer.setClipChildren(!liquidDock);
        dockLayer.setClipToPadding(!liquidDock);
        dockLayer.addView(dock, floating);
        dock.addOnLayoutChangeListener(
                (v, l, t, r, b, ol, ot, or, ob) -> {
                    if (b - t == ob - ot || navigationDock != dock) return;
                    for (int i = 0; i < contentHost.getChildCount(); i++)
                        if (contentHost.getChildAt(i) instanceof ChromeScrollView)
                            reserveWidgetViewport((ScrollView) contentHost.getChildAt(i));
                });
        layer.addView(dockLayer, new FrameLayout.LayoutParams(-1, -1));
        root.addView(layer, new LinearLayout.LayoutParams(-1, 0, 1));
        page.setPadding(dp(24), dp(20), dp(24), dp(100));
        reserveWidgetViewport(scroll);
    }

    void buildMainPage() {
        Store.frame(this, () -> buildMainFrame());
    }

    void buildMainFrame() {
        if ((section >= Routes.WIDGET && section <= Routes.LIVE || section >= 1000)
                && !AppFeatures.allowed(section)) {
            section = Routes.DISPLAY;
            sectionHistory.removeIf(route -> route >= 5 && route <= 7 || route >= 1000);
        }
        page.setPadding(dp(24), dp(20), dp(24), dp(112));
        if (section >= 0) {
            TextView back = glassText("‹ " + backLabel(), 16, accent);
            GlassMaterial.attach(back, GlassMaterial.Role.FLOATING, 24);
            back.setPadding(dp(16), dp(8), dp(16), dp(8));
            back.setMinHeight(dp(48));
            back.setGravity(Gravity.CENTER_VERTICAL);
            ChromeScrollView.owner(page).bindBack(back);
            UiStyle.touch(back);
            UiHaptics.bind(
                    back,
                    v -> {
                        navigateBack();
                    });
        }
        String[] titles = NavigationTabs.TITLES;
        String pageTitle =
                section < 0
                        ? titles[tab]
                        : section == Routes.QUOTA_DETAIL
                                ? Store.shortTitle(this, sectionScope)
                                : SettingsRoutes.title(section);
        if (!isCodex() && section == Routes.UPDATES) pageTitle = "Codex 更新与通知";
        if (!isCodex() && section == Routes.STORAGE) pageTitle = "Codex 存储管理";
        TextView title = text(pageTitle, section == Routes.ACCOUNT ? 34 : 32, fg);
        title.setTypeface(UiStyle.typeface(this, true));
        page.addView(title);
        ChromeScrollView.owner(page).bindTitle(title);
        if (section < 0 && tab == NavigationTabs.QUOTA) homePlatformChooser();
        if (section >= 0) {
            if (section == Routes.ACCOUNT) account();
            if (section == Routes.APPEARANCE) theme();
            if (section == Routes.PERMISSIONS) permissions();
            if (section == Routes.ABOUT) {
                row(page, "版本", appVersion(), () -> info("GPT 额度窗", appVersion() + " · 非官方客户端"));
                if (isClaude())
                    row(page, "额度范围", "Claude · 5H / 本周", () -> info("额度范围", "Claude · 5H / 本周"));
                else row(page, "额度范围", "Work / Codex", () -> scopeInfo());
                row(page, "用户隐私政策", "本机数据与权限", () -> openSection(Routes.PRIVACY));
            }
            if (section == Routes.QUOTA_DETAIL) {
                quotaDetail();
            }
            if (AppFeatures.REGISTRY.route(section) != null) {
                surfaceSettings(section);
            }
            if (section == Routes.UPDATES) {
                remindersPage();
            }
            if (section == Routes.LOW_ALERT) {
                alerts();
                surfacePermission();
            }
            if (section == Routes.SCOPE) {
                sharedSelection();
            }
            if (section == Routes.PRIVACY) {
                privacyPolicy();
            }
            if (section == Routes.DISPLAY) display();
            if (section == Routes.LEGACY_UPDATES) remindersPage();
            if (section == Routes.STORAGE) page.addView(new QuotaStoragePage(this));
        } else if (tab == NavigationTabs.QUOTA) {
            platforms.definition().home.render(this);
        } else if (tab == NavigationTabs.RECORDS) {
            platforms.definition().records.render(this);
        } else if (tab == NavigationTabs.ANALYSIS) {
            platforms.definition().analysis.render(this);
        } else settingsPage();
    }

    void quotaDetail() {
        HomePage.quotaDetail(this);
    }

    void surfaceSettings(int target) {
        SettingsPages.surface(this, target);
    }

    void meter(LinearLayout b, int scope, int size) {
        HomePage.meter(this, b, scope, size);
    }

    void overview() {
        HomePage.overview(this);
    }

    void homePlatformChooser() {
        HomePage.homePlatformChooser(this);
    }

    void claudeEmpty(String label) {
        HomePage.claudeEmpty(this, label);
    }

    void claudeRecordsPage() {
        HomePage.claudeRecordsPage(this);
    }

    void claudeOverview() {
        HomePage.claudeOverview(this);
    }

    String claudeErrorText() {
        return HomePage.claudeErrorText(this);
    }

    void claudeMeter(
            LinearLayout parent,
            String label,
            double used,
            long reset,
            boolean stack,
            boolean second) {
        HomePage.claudeMeter(this, parent, label, used, reset, stack, second);
    }

    void finishWizard() {
        WizardPage.finishWizard(this);
    }

    void clearWizardExit() {
        WizardPage.clearWizardExit(this);
    }

    void renderWizard(LinearLayout root) {
        WizardPage.renderWizard(this, root);
    }

    void updateWizardFooter() {
        WizardPage.updateWizardFooter(this);
    }

    final Map<String, Integer> wizardHeaderHeights = new HashMap<>();

    int wizardHeaderHeight(TextView view, String[] captions, int minimum) {
        return WizardPage.wizardHeaderHeight(this, view, captions, minimum);
    }

    void wizardLoginButton(LinearLayout body) {
        WizardPage.wizardLoginButton(this, body);
    }

    void buildWizardPage() {
        WizardPage.buildWizardPage(this);
    }

    void buildWizardFrame() {
        WizardPage.buildWizardFrame(this);
    }

    String wizardSurfaceTitle() {
        return WizardPage.wizardSurfaceTitle(this);
    }

    void bindWizardRing(View v) {
        WizardPage.bindWizardRing(this, v);
    }

    void requestWizardQuota(boolean force) {
        WizardPage.requestWizardQuota(this, force);
    }

    void updateWizardQuota() {
        WizardPage.updateWizardQuota(this);
    }

    void scopeInfo() {
        AccountPage.scopeInfo(this);
    }

    void login() {
        startActivity(new Intent(this, LoginActivity.class));
    }

    void pin() {
        AppWidgetManager m = AppWidgetManager.getInstance(this);
        if (m.isRequestPinAppWidgetSupported())
            m.requestPinAppWidget(new ComponentName(this, QuotaWidget.class), null, null);
        else toast("长按桌面 → 小组件 → GPT 额度窗");
    }

    boolean notificationAllowed() {
        return Surfaces.permission(this);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (platforms.result(request, result, data)) return;
        if ((request == RequestCodes.EXPORT_BACKUP || request == RequestCodes.IMPORT_BACKUP)
                && result == RESULT_OK
                && data != null) {
            if (backup != null) backup.result(data.getData());
            else {
                backup = new Backup(this);
                backup.resume(data.getData(), request == RequestCodes.IMPORT_BACKUP);
            }
        }
    }

    void chooseFont() {
        SettingsPage.chooseFont(this);
    }

    void chooseLanguage() {
        SettingsPage.chooseLanguage(this);
    }

    String recordsAppearanceKey;

    boolean refreshAnalysis(View view) {
        return HomePage.refreshAnalysis(this, view);
    }

    boolean refreshRecords(View view) {
        return HomePage.refreshRecords(this, view);
    }

    void recordsPage() {
        HomePage.recordsPage(this);
    }

    String settingsAppearanceKey;

    String settingsStructure() {
        return SettingsPage.settingsStructure(this);
    }

    String settingsAppearance() {
        return SettingsPage.settingsAppearance(this);
    }

    String appVersion() {
        return SettingsPage.appVersion(this);
    }

    String settingState(String key) {
        return SettingsPage.settingState(this, key);
    }

    void refreshSettingsFonts(View v) {
        SettingsPage.refreshSettingsFonts(this, v);
    }

    void refreshSettingsStates(View v) {
        SettingsPage.refreshSettingsStates(this, v);
    }

    void settingsGroup(String name, boolean first) {
        SettingsPage.settingsGroup(this, name, first);
    }

    void settingsSeparator() {
        SettingsPage.settingsSeparator(this);
    }

    void settingsPage() {
        SettingsPage.settingsPage(this);
    }

    void account() {
        AccountPage.account(this);
    }

    void openGeminiUsage() {
        platforms.openGeminiUsage();
    }

    void selectAccountPlatform(boolean claude) {
        AccountPage.selectAccountPlatform(this, claude);
    }

    void accountGroup(String name, String help, int helpSize) {
        AccountPage.accountGroup(this, name, help, helpSize);
    }

    void accountAction(TextView action) {
        AccountPage.accountAction(this, action);
    }

    void chooseInterval(LinearLayout b) {
        SettingsPage.chooseInterval(this, b);
    }

    void chooseInterval(LinearLayout b, Runnable refresh) {
        SettingsPage.chooseInterval(this, b, refresh);
    }

    int intervalIndex() {
        return SettingsPage.intervalIndex(this);
    }

    void polling() {
        SettingsPage.polling(this);
    }

    void chooseScope(boolean second) {
        SettingsPage.chooseScope(this, second);
    }

    void display() {
        SettingsPage.display(this);
    }

    void previews() {
        SettingsPage.previews(this);
    }

    void alerts() {
        SettingsPage.alerts(this);
    }

    ValueAnimator themeAnimator;

    AlertDialog colorPanel;

    ColorEditSession colorSession;

    void refreshTheme(boolean animate) {
        PageUi.refreshTheme(this, animate);
    }

    void applyThemePalette(ThemeColors p) {
        PageUi.applyThemePalette(this, p);
    }

    void theme() {
        SettingsPage.theme(this);
    }

    void privacyPolicy() {
        SettingsPage.privacyPolicy(this);
    }

    void updatePalette(View v, ThemeColors palette, WidgetAppearance appearance) {
        PageUi.updatePalette(this, v, palette, appearance);
    }

    void colorDialog() {
        SettingsPage.colorDialog(this);
    }

    void permissions() {
        SettingsPage.permissions(this);
    }

    void query() {
        if (UiQueryTask.running) return;
        UiQueryTask.start(this);
        querying = true;
        refreshQueryButtons();
    }

    void permission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
            requestPermissions(
                    new String[] {"android.permission.POST_NOTIFICATIONS"},
                    RequestCodes.NOTIFICATION_PERMISSION);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        Surfaces.refresh(this);
        if (code == 9
                && notificationAllowed()
                && prefs().getBoolean("flash", false)
                && DeviceCapabilities.current().system == DeviceProfile.SystemFamily.HYPER_OS)
            HyperOsShizuku.request(this);
        render();
    }

    void manual() {
        SettingsPage.manual(this);
    }

    void export() {
        SettingsPage.export(this);
    }

    void toast(String s) {
        Toast.makeText(this, UiStrings.t(this, s), Toast.LENGTH_LONG).show();
    }

    final PlatformController platforms = new PlatformController(this);
}
