package com.shwan.quotaglass;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Translates only presentation strings; stored quota/parser semantics stay unchanged. */
final class UiStrings {

    private static volatile Catalog catalog;

    private static final class Template {

        final Pattern pattern;

        final JSONArray target;

        Template(JSONObject value) throws JSONException {
            JSONArray source = value.getJSONArray("source");
            target = value.getJSONArray("target");
            StringBuilder regex = new StringBuilder("\\A");
            for (int i = 0; i < source.length(); i++)
                regex.append(
                        source.isNull(i) ? "(.{0,1024}?)" : Pattern.quote(source.getString(i)));
            pattern = Pattern.compile(regex.append("\\z").toString(), Pattern.DOTALL);
        }
    }

    private static final class Catalog {

        final Map<String, String> exact;

        final List<Template> templates;

        Catalog(Map<String, String> exact, List<Template> templates) {
            this.exact = Collections.unmodifiableMap(exact);
            this.templates = Collections.unmodifiableList(templates);
        }
    }

    static boolean english(Context c) {
        if (Build.VERSION.SDK_INT >= 33) {
            LocaleList locales = c.getSystemService(LocaleManager.class).getApplicationLocales();
            if (!locales.isEmpty()) return locales.get(0).getLanguage().equals("en");
        }
        return UiPreferences.p(c).getInt(PreferenceKeys.LANGUAGE, 0) == 1;
    }

    static Context localized(Context base) {
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        cfg.setLocales(new LocaleList(english(base) ? Locale.ENGLISH : Locale.SIMPLIFIED_CHINESE));
        return base.createConfigurationContext(cfg);
    }

    static void load(Context context) {
        catalog(context);
    }

    private static Catalog catalog(Context context) {
        Catalog current = catalog;
        if (current != null) return current;
        synchronized (UiStrings.class) {
            if (catalog != null) return catalog;
            try {
                JSONObject object = new JSONObject(asset(context, "ui-en.json"));
                Map<String, String> exact = new HashMap<>();
                Iterator<String> iterator = object.keys();
                while (iterator.hasNext()) {
                    String key = iterator.next();
                    exact.put(key, object.getString(key));
                }
                List<Template> templates = new ArrayList<>();
                for (String row : asset(context, "ui-templates.txt").split("\n"))
                    if (!row.trim().isEmpty()) templates.add(new Template(new JSONObject(row)));
                current = new Catalog(exact, templates);
                catalog = current;
                return current;
            } catch (Exception error) {
                throw new IllegalStateException("Translation catalog unavailable", error);
            }
        }
    }

    private static String asset(Context context, String name) throws IOException {
        try (InputStream input = context.getAssets().open(name);
                ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) bytes.write(buffer, 0, count);
            return bytes.toString("UTF-8");
        }
    }

    static String t(Context context, CharSequence raw) {
        if (raw == null) return "";
        String value = raw.toString();
        return english(context) ? translate(catalog(context), value, 0) : value;
    }

    private static String translate(Catalog values, String text, int depth) {
        String exact = values.exact.get(text);
        if (exact != null) return exact;
        if (depth >= 3 || text.length() > 4096) return text;
        for (Template template : values.templates) {
            Matcher match = template.pattern.matcher(text);
            if (!match.matches()) continue;
            StringBuilder result = new StringBuilder();
            int argument = 0;
            for (int i = 0; i < template.target.length(); i++)
                result.append(
                        template.target.isNull(i)
                                ? translate(values, match.group(++argument), depth + 1)
                                : template.target.optString(i));
            return result.toString();
        }
        return text;
    }

    static String format(Context context, String chinese, String english, Object... arguments) {
        return String.format(
                english(context) ? Locale.ENGLISH : Locale.SIMPLIFIED_CHINESE,
                english(context) ? english : chinese,
                arguments);
    }

    static String quantity(
            Context context, long count, String chinese, String singular, String plural) {
        return String.format(
                english(context) ? Locale.ENGLISH : Locale.SIMPLIFIED_CHINESE,
                english(context) ? (count == 1 ? singular : plural) : chinese,
                count);
    }

    static CharSequence[] items(Context c, CharSequence[] values) {
        CharSequence[] result = new CharSequence[values.length];
        for (int i = 0; i < values.length; i++) result[i] = t(c, values[i]);
        return result;
    }

    static void language(Activity a, int value) {
        Store.p(a).edit().putInt(PreferenceKeys.LANGUAGE, value).apply();
        if (Build.VERSION.SDK_INT >= 33) {
            a.getSystemService(LocaleManager.class)
                    .setApplicationLocales(
                            new LocaleList(
                                    value == 1 ? Locale.ENGLISH : Locale.SIMPLIFIED_CHINESE));
        } else a.recreate();
        Surfaces.refresh(a);
    }

    /** Apply restored locale intent, then recreate so Context, fonts and motion all rebind. */
    static void restored(Activity a, boolean includesLanguage) {
        if (includesLanguage && Build.VERSION.SDK_INT >= 33) {
            LocaleList target =
                    new LocaleList(
                            Store.p(a).getInt(PreferenceKeys.LANGUAGE, 0) == 1
                                    ? Locale.ENGLISH
                                    : Locale.SIMPLIFIED_CHINESE);
            LocaleManager manager = a.getSystemService(LocaleManager.class);
            if (!target.equals(manager.getApplicationLocales())) {
                manager.setApplicationLocales(target);
                // Android recreates the activity for the changed app locale.
                return;
            }
        }
        a.recreate();
    }
}
