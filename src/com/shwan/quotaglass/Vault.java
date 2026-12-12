package com.shwan.quotaglass;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Account bearer token stays encrypted in private storage; no password or refresh token. */
public final class Vault {

    static final String ALIAS = "quota_session_v010";

    static SecretKey key() throws Exception {
        KeyStore k = KeyStore.getInstance("AndroidKeyStore");
        k.load(null);
        if (!k.containsAlias(ALIAS)) {
            KeyGenerator g = KeyGenerator.getInstance("AES", "AndroidKeyStore");
            g.init(
                    new KeyGenParameterSpec.Builder(
                                    ALIAS,
                                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                            .build());
            g.generateKey();
        }
        return (SecretKey) k.getKey(ALIAS, null);
    }

    static synchronized void stageSession(Context c, String token, SharedPreferences.Editor edit)
            throws Exception {
        if (!com.shwan.quotaglass.data.SessionToken.wellFormed(token))
            throw new Exception("登录凭据无效");
        Cipher x = Cipher.getInstance("AES/GCM/NoPadding");
        x.init(Cipher.ENCRYPT_MODE, key());
        String v =
                Base64.encodeToString(x.getIV(), 2)
                        + ":"
                        + Base64.encodeToString(x.doFinal(token.getBytes("UTF-8")), 2);
        MiQuotaWidget.invalidate(c);
        Store.clearAccount(edit);
        edit.putString(PreferenceKeys.SESSION, v);
    }

    static synchronized void save(Context c, String token) throws Exception {
        SharedPreferences.Editor e = Store.p(c).edit();
        stageSession(c, token, e);
        boolean saved = e.commit();
        QueryState.changed(c);
        QuotaHistoryStore.accountChanged(c);
        if (!saved) throw new IOException("Unable to save session");
    }

    static synchronized String get(Context c) throws Exception {
        String v = Store.p(c).getString(PreferenceKeys.SESSION, null);
        if (v == null) throw new Exception("请先登录 ChatGPT");
        String[] a = v.split(":", -1);
        if (a.length != 2 || a[0].isEmpty() || a[1].isEmpty())
            throw new GeneralSecurityException("Malformed session envelope");
        Cipher x = Cipher.getInstance("AES/GCM/NoPadding");
        x.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(a[0], 2)));
        return new String(x.doFinal(Base64.decode(a[1], 2)), "UTF-8");
    }

    static boolean connected(Context c) {
        String value = Store.p(c).getString(PreferenceKeys.SESSION, null);
        if (value == null || value.length() > 25000) return false;
        try {
            String[] parts = value.split(":", -1);
            return parts.length == 2
                    && Base64.decode(parts[0], 2).length == 12
                    && Base64.decode(parts[1], 2).length >= 16;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    static synchronized void clear(Context c) {
        MiQuotaWidget.invalidate(c);
        SharedPreferences.Editor e = Store.p(c).edit().remove(PreferenceKeys.SESSION);
        Store.clearAccount(e);
        e.apply();
        QueryState.changed(c);
        QuotaHistoryStore.accountChanged(c);
    }
}
