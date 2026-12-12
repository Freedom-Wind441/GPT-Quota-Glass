package com.shwan.quotaglass;

import android.view.*;
import android.widget.*;
import com.shwan.quotaglass.core.QuotaSnapshot;
import org.json.*;
import java.nio.file.*;
import java.util.*;

public class SettingsTest {
    static int checks;

    static void check(boolean value, String why) {
        checks++;
        if (!value) throw new AssertionError(why);
    }

    static JSONObject dump(View view, int x, int y) throws Exception {
        JSONObject o =
                new JSONObject()
                        .put("x", x + view.left)
                        .put("y", y + view.top)
                        .put("w", view.getWidth())
                        .put("h", view.getHeight());
        if (view instanceof TextView) {
            TextView t = (TextView) view;
            o.put("text", t.text)
                    .put("lines", new JSONArray(t.lines))
                    .put("size", t.size)
                    .put("color", t.color)
                    .put("gravity", t.gravity)
                    .put("bold", t.typeface.isBold())
                    .put("pl", t.pl)
                    .put("pt", t.pt)
                    .put("button", "compare:button".equals(t.getTag()));
        }
        if (view instanceof android.view.ViewGroup) {
            JSONArray list = new JSONArray();
            android.view.ViewGroup g = (android.view.ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++)
                list.put(dump(g.getChildAt(i), x + view.left, y + view.top));
            o.put("children", list);
        }
        return o;
    }

    public static void main(String[] args) throws Exception {
        TextView.glyphs =
                new JSONObject(
                        new String(
                                Files.readAllBytes(Paths.get("build/settings-glyphs.json")),
                                "UTF-8"));
        UiStrings.english =
                new JSONObject(
                        new String(Files.readAllBytes(Paths.get("assets/ui-en.json")), "UTF-8"));
        for (boolean claude : new boolean[] {false, true})
            for (boolean english : new boolean[] {false, true}) {
                MainActivity app = new MainActivity();
                app.claude = claude;
                app.english = english;
                app.settingsPage();
                AdaptiveSettingsRow gemini = null;
                for (int i = 0; i < app.page.getChildCount(); i++) {
                    View child = app.page.getChildAt(i);
                    if (child instanceof AdaptiveSettingsRow
                            && "platformUsage:gemini".equals(((AdaptiveSettingsRow) child).stateKey)) {
                        check(gemini == null, "one Gemini shortcut on the settings landing page");
                        gemini = (AdaptiveSettingsRow) child;
                    }
                }
                check(gemini != null, "Gemini usage shortcut is missing from the settings landing page");
                TextView title = (TextView) ((android.view.ViewGroup) gemini.getChildAt(0)).getChildAt(0);
                check(title.text.equals(english ? "Gemini usage" : "Gemini 用量"), "Gemini shortcut label");
                check(((TextView) gemini.getChildAt(1)).text.equals(english
                        ? "Read in app" : "应用内读取"), "Gemini shortcut destination");
                android.os.SystemClock.now += 400;
                gemini.performClick();
                check(app.geminiClicks == 1 && app.navigations == 0 && app.isClaude() == claude,
                        "Gemini shortcut opens official usage without switching platform");
            }
        JSONObject visual = new JSONObject();
        for (boolean english : new boolean[] {false, true})
            for (int family : new int[] {0, 3})
                for (float scale : new float[] {1, 1.3f, 2, 2.6f})
                    for (int width : new int[] {240, 304, 360, 520}) {
                        MainActivity a = new MainActivity();
                        a.english = english;
                        a.fontMode = family;
                        a.getResources().getDisplayMetrics().scaledDensity = scale;
                        a.settingsPage();
                        a.page.measure(
                                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                                0);
                        a.page.layout(0, 0, width, a.page.getMeasuredHeight());
                        int entries = 0, groups = 0, separators = 0, arrowRight = -1;
                        for (int i = 0; i < a.page.getChildCount(); i++) {
                            View v = a.page.getChildAt(i);
                            if (v instanceof AdaptiveSettingsRow) {
                                AdaptiveSettingsRow row = (AdaptiveSettingsRow) v;
                                entries++;
                                check(row.getHeight() >= 48, "touch target minimum");
                                View name = row.getChildAt(0),
                                        arrow = row.getChildAt(row.getChildCount() - 1);
                                check(
                                        name.left == 0 && name.right <= arrow.left - 12,
                                        "title uses fixed left edge and leaves arrow gutter");
                                check(arrow.right == width, "arrow aligns to common right edge");
                                if (arrowRight < 0) arrowRight = arrow.right;
                                else check(arrowRight == arrow.right, "arrows share baseline edge");
                                check(
                                        arrow.top >= 0 && arrow.bottom <= row.getHeight(),
                                        "arrow inside touch area");
                                if (row.getChildCount() == 3) {
                                    View state = row.getChildAt(1);
                                    check(
                                            state.left >= 0 && state.right == arrow.left - 12,
                                            "state right aligned with exact 12dp gutter");
                                    check(
                                            state.top >= 0 && state.bottom <= row.getHeight(),
                                            "status height fully accommodated");
                                    check(
                                            name.right <= state.left - 12
                                                    || name.bottom + 4 <= state.top,
                                            "text regions never overlap");
                                }
                                check(
                                        Math.abs(PressMotion.settings.get(row) - 1.012f) < .00001,
                                        "scoped press amplitude");
                            } else if (v instanceof TextView) groups++;
                            else if ("theme:settings-separator".equals(v.getTag())) separators++;
                        }
                        check(
                                entries == 13 && groups == 3 && separators == 3,
                                "three groups and thirteen entries, three subtle boundaries and no high-weight onboarding button");
                        if (!english && family == 0 && scale == 1 && width == 304) {
                            visual.put("after", dump(a.page, 0, 0));
                            for (int i = 0; i < a.page.getChildCount(); i++)
                                if (a.page.getChildAt(i) instanceof AdaptiveSettingsRow)
                                    check(
                                            a.page.getChildAt(i).getHeight() == 54,
                                            "ordinary Chinese rows uniformly single-line 54dp");
                            String[] keys = {
                                "theme",
                                "font",
                                "language",
                                "display",
                                "platform",
                                "account",
                                "platformUsage:gemini",
                                "",
                                "",
                                "",
                                "permission",
                                "",
                                "version"
                            };
                            int rowIndex = 0;
                            for (int i = 0; i < a.page.getChildCount(); i++)
                                if (a.page.getChildAt(i) instanceof AdaptiveSettingsRow) {
                                    AdaptiveSettingsRow row =
                                            (AdaptiveSettingsRow) a.page.getChildAt(i);
                                    check(
                                            row.stateKey.equals(keys[rowIndex++]),
                                            "thirteen states keep intended order");
                                    android.os.SystemClock.now += 400;
                                    int before = a.navigations + a.fontClicks + a.languageClicks + a.geminiClicks;
                                    row.performClick();
                                    int after = a.navigations + a.fontClicks + a.languageClicks + a.geminiClicks;
                                    row.performClick();
                                    check(
                                            a.navigations + a.fontClicks + a.languageClicks + a.geminiClicks
                                                    == after,
                                            "repeat tap suppressed");
                                    if (rowIndex == 10) {
                                        check(
                                                MainActivity.dialog != null,
                                                "backup opens original chooser");
                                        MainActivity.dialog.items.accept(null, 0);
                                        check(
                                                a.backup != null && !a.backup.restore,
                                                "backup export preserved");
                                        MainActivity.dialog.items.accept(null, 1);
                                        check(a.backup.restore, "backup restore preserved");
                                    } else
                                        check(
                                                after == before + 1,
                                                "each non-backup entry invokes one original action");
                                    int[] target = {1, -1, -1, 12, -1, 0, -1, 8, 14, -1, 2, -1, 3};
                                    if (target[rowIndex - 1] >= 0)
                                        check(
                                                a.lastTarget == target[rowIndex - 1],
                                                "original section target retained");
                                }
                            check(
                                    a.wizard
                                            && a.step == 0
                                            && a.section == -1
                                            && a.sectionHistory.isEmpty(),
                                    "onboarding retains complete initial state");
                        }
                    }
        MainActivity a = new MainActivity();
        a.settingsPageBefore();
        a.page.measure(View.MeasureSpec.makeMeasureSpec(304, View.MeasureSpec.EXACTLY), 0);
        a.page.layout(0, 0, 304, a.page.getMeasuredHeight());
        visual.put("before", dump(a.page, 0, 0));
        a = new MainActivity();
        a.settingsPage();
        View first = a.page.getChildAt(1);
        for (QuotaSnapshot.Authentication auth : QuotaSnapshot.Authentication.values()) {
            Store.auth = auth;
            a.refreshSettingsStates(a.page);
            check(
                    a.settingState("account").equals(QuotaText.connectionStatus(auth)),
                    "actual immutable authentication, not token-presence guess");
            check(a.page.getChildAt(1) == first, "state refresh preserves view identity");
        }
        AdaptiveSettingsRow longRow = (AdaptiveSettingsRow) first;
        longRow.status("这是用于检查布局的很长状态文字，不能覆盖功能名称或右侧箭头，也不能缩小字体。Long state for layout verification.");
        a.page.measure(View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY), 0);
        a.page.layout(0, 0, 240, a.page.getMeasuredHeight());
        View name = longRow.getChildAt(0),
                state = longRow.getChildAt(1),
                arrow = longRow.getChildAt(2);
        check(
                name.bottom + 4 <= state.top && state.right == arrow.left - 12,
                "long dynamic state falls back below title with common right edge");
        check(
                state.bottom <= longRow.getHeight() && longRow.getHeight() > 54,
                "long state increases height without cropping");
        longRow.status("液态玻璃");
        a.page.measure(View.MeasureSpec.makeMeasureSpec(304, View.MeasureSpec.EXACTLY), 0);
        check(
                longRow.getMeasuredHeight() == 54,
                "short status restores single row without rebuilding view");
        for (boolean dark : new boolean[] {false, true})
            for (int seed :
                    new int[] {
                        0xff007aff, 0xff267a65, 0xff8758d1, 0xffdf634c, 0xff000000, 0xffffffff
                    })
                for (int mode = 0; mode < 3; mode++) {
                    MainActivity theme = new MainActivity();
                    theme.mode = mode;
                    ThemeColors colors = new ThemeColors(seed, dark);
                    theme.colors = colors;
                    theme.fg = colors.fg;
                    theme.muted = colors.muted;
                    theme.accent = colors.accent;
                    theme.settingsPage();
                    check(
                            ThemeColors.contrast(colors.fg, colors.background) >= 4.5
                                    && ThemeColors.contrast(colors.muted, colors.background) >= 4.5,
                            "inherited foreground/secondary readability in light/dark colors");
                    check(
                            theme.settingState("theme").equals(UiStyle.NAMES[mode]),
                            "all three material states preserve actual mode");
                }
        a.pm.version = "9.8.7";
        check(a.settingState("version").equals("V9.8.7"), "version read from package metadata");
        a.notification = false;
        check(
                a.settingState("permission").equals("通知未允许"),
                "permission only claims notification scope");
        AdaptiveSettingsRow row = (AdaptiveSettingsRow) first;
        android.os.SystemClock.now += 400;
        a.paging = true;
        int nav = a.navigations;
        row.performClick();
        check(a.navigations == nav, "transition ignores queued navigation");
        check(
                !UiStrings.english.has("通知触发条件")
                        || UiStrings.english.optString("触发条件").equals("Trigger Conditions"),
                "trigger wording semantics");
        Files.createDirectories(Paths.get("docs/v0416"));
        Files.write(
                Paths.get("docs/v0416/settings-host-layout.json"),
                visual.toString(2).getBytes("UTF-8"));
        System.out.println(
                "PASS settings production builder/layout: "
                        + checks
                        + " assertions, 64 font/size/language/width scenarios; Android framework measurement substitutes, no device evidence");
    }
}
