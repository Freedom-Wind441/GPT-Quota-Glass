package com.shwan.quotaglass;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Encrypt the background query's organization identifier; never stores the cookie. */
final class ClaudeOrgVault {

    private static final String ALIAS = "quota_claude_org_v1";

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias(ALIAS)) {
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
        return (SecretKey) ks.getKey(ALIAS, null);
    }

    static synchronized String encrypt(String org) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key());
        return Base64.encodeToString(c.getIV(), Base64.NO_WRAP)
                + ":"
                + Base64.encodeToString(c.doFinal(org.getBytes("UTF-8")), Base64.NO_WRAP);
    }

    static synchronized String decrypt(String data) throws Exception {
        String[] a = data.split(":", -1);
        if (a.length != 2) throw new IllegalArgumentException("invalid data");
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(
                Cipher.DECRYPT_MODE,
                key(),
                new GCMParameterSpec(128, Base64.decode(a[0], Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(a[1], Base64.NO_WRAP)), "UTF-8");
    }

    private ClaudeOrgVault() {}
}
