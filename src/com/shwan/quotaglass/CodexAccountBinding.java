package com.shwan.quotaglass;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Local owner lookup. Call only after this bearer successfully returned a valid Codex response.
 * Claims are not proof on their own and neither the token nor raw identifiers are persisted here.
 */
final class CodexAccountBinding {

    private static final String SALT = "codex_owner_salt", PREFIX = "codex_owner_v1_";

    private CodexAccountBinding() {}

    static boolean bindVerified(Context c, String token, long epoch) {
        return bindVerified(c, token, epoch, () -> true);
    }

    static boolean bindVerified(Context c, String token, long epoch, BooleanSupplier allowed) {
        synchronized (Vault.class) {
            try {
                if (!allowed.getAsBoolean() || epoch != QueryState.generation(c)) return false;
                String[] parts = token.split("\\.", -1);
                if (parts.length != 3 || parts[1].isEmpty() || parts[1].length() > 16000)
                    return false;
                JSONObject body =
                        new JSONObject(
                                new String(
                                        Base64.getUrlDecoder().decode(parts[1]),
                                        StandardCharsets.UTF_8));
                JSONObject auth = body.optJSONObject("https://api.openai.com/auth");
                Object a = auth == null ? null : auth.opt("chatgpt_account_id"),
                        u = body.opt("sub");
                if (!(a instanceof String) || !(u instanceof String)) return false;
                String account = (String) a, user = (String) u;
                if (!account.matches("[A-Za-z0-9_-]{1,128}")
                        || !user.matches("[A-Za-z0-9_|:-]{1,256}")) return false;
                SharedPreferences p = Store.p(c);
                String salt = p.getString(SALT, "");
                if (salt.isEmpty()) {
                    salt = UUID.randomUUID().toString();
                    if (!p.edit().putString(SALT, salt).commit()) return false;
                }
                String material = "openai\u0000" + salt + "\u0000" + user + "\u0000" + account;
                byte[] digest =
                        MessageDigest.getInstance("SHA-256")
                                .digest(material.getBytes(StandardCharsets.UTF_8));
                StringBuilder hex = new StringBuilder();
                for (byte b : digest) hex.append(String.format(Locale.ROOT, "%02x", b & 0xff));
                String key = PREFIX + hex, current = QuotaHistoryStore.currentAccount(c);
                String known = p.getString(key, "");
                if (known.isEmpty()) {
                    p.edit().putString(key, current).commit();
                    return false;
                }
                if (known.equals(current)) return false;
                // Never reassign values manually entered or recorded during the provisional
                // session.
                for (int i = 0; i < 4; i++) if (p.contains("v" + i)) return false;
                if (p.contains("query_at")) return false;
                SharedPreferences.Editor edit = p.edit();
                Store.clearAccount(edit);
                edit.putString(QuotaHistoryStore.ACCOUNT, known);
                boolean committed = edit.commit();
                QueryState.changed(c);
                MiQuotaWidget.invalidate(c);
                // Failed disk persistence may still change memory: fence the in-flight request.
                return committed || known.equals(p.getString(QuotaHistoryStore.ACCOUNT, ""));
            } catch (Exception ignored) {
                return false;
            }
        }
    }
}
