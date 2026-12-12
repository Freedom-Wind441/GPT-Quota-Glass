package com.shwan.quotaglass;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/**
 * Local Xiaomi focus protocol. quota_status is an honest app-defined business identifier. Protocol
 * reference: dev.mi.com pId=2131, checked 2026-10-26. No vendor SDK dependency.
 */
final class HyperOsPayload {

    static final String PICTURE = "miui.focus.pic_quota";

    static String build(int protocol, boolean island, String title, String content, String chip) {
        return build(protocol, island, title, content, chip, -1, "", "", false);
    }

    static String build(
            int protocol,
            boolean island,
            String title,
            String content,
            String chip,
            int progress,
            String reset,
            String second,
            boolean preview) {
        return build(
                protocol,
                island,
                title,
                content,
                chip,
                progress,
                reset,
                second,
                preview,
                ColorPreferences.DEFAULT);
    }

    static String build(
            int protocol,
            boolean island,
            String title,
            String content,
            String chip,
            int progress,
            String reset,
            String second,
            boolean preview,
            int seed) {
        if (protocol != 2 && protocol != 3) return null;
        String color = String.format(Locale.ROOT, "#%06X", seed & 0xffffff);
        try {
            JSONObject body =
                    new JSONObject()
                            .put("protocol", 1)
                            .put("business", "quota_status")
                            .put("enableFloat", false)
                            .put("islandFirstFloat", false)
                            .put("updatable", true)
                            .put("reopen", "reopen")
                            .put("filterWhenNoPermission", false)
                            .put("ticker", title)
                            .put("aodTitle", title)
                            .put(
                                    "baseInfo",
                                    new JSONObject()
                                            .put("type", 2)
                                            .put("title", title)
                                            .put("content", content)
                                            .put("subTitle", second)
                                            .put("subContent", reset));
            if (progress >= 0)
                body.put(
                        "progressInfo",
                        new JSONObject()
                                .put("progress", Math.max(0, Math.min(100, progress)))
                                .put("colorProgress", color)
                                .put("colorProgressEnd", color));
            if (protocol == 3 && island) {
                JSONObject pic = new JSONObject().put("type", 1).put("pic", PICTURE);
                JSONObject left =
                        new JSONObject()
                                .put("type", 1)
                                .put("picInfo", pic)
                                .put(
                                        "textInfo",
                                        new JSONObject().put("title", chip).put("content", title));
                JSONObject big = new JSONObject().put("imageTextInfoLeft", left);
                if (progress >= 0)
                    big.put(
                            "progressTextInfo",
                            new JSONObject()
                                    .put(
                                            "progressInfo",
                                            new JSONObject()
                                                    .put(
                                                            "progress",
                                                            Math.max(0, Math.min(100, progress)))
                                                    .put("colorReach", color))
                                    .put("textInfo", new JSONObject().put("title", chip)));
                else big.put("picInfo", pic);
                body.put(
                        "param_island",
                        new JSONObject()
                                .put("islandProperty", 1)
                                .put("islandTimeout", preview ? 8 : 43200)
                                .put("islandOrder", false)
                                .put("bigIslandArea", big)
                                .put("smallIslandArea", new JSONObject().put("picInfo", pic)));
            }
            return new JSONObject().put("param_v2", body).toString();
        } catch (JSONException invalid) {
            throw new IllegalArgumentException("Invalid focus content", invalid);
        }
    }

    private HyperOsPayload() {}
}
