package com.shwan.quotaglass;

import android.util.Base64;

import org.json.JSONObject;

import java.security.SecureRandom;

import javax.crypto.Cipher;

/** Legacy exports remain readable; all new KDF metadata is authenticated. */
final class BackupEnvelope {

    static final int VERSION = 2, ITERATIONS = 600000;

    static final String KDF = "PBKDF2-HMAC-SHA256";

    static JSONObject encrypt(JSONObject value, String password) throws Exception {
        byte[] salt = new byte[16], iv = new byte[12];
        SecureRandom random = new SecureRandom();
        random.nextBytes(salt);
        random.nextBytes(iv);
        Cipher cipher = BackupCrypto.cipher(Cipher.ENCRYPT_MODE, password, salt, iv, ITERATIONS);
        cipher.updateAAD(header());
        return new JSONObject()
                .put("version", VERSION)
                .put("kdf", KDF)
                .put("iterations", ITERATIONS)
                .put("salt", Base64.encodeToString(salt, 2))
                .put("iv", Base64.encodeToString(iv, 2))
                .put(
                        "data",
                        Base64.encodeToString(
                                cipher.doFinal(value.toString().getBytes("UTF-8")), 2));
    }

    static JSONObject decrypt(JSONObject envelope, String password) throws Exception {
        int version = envelope.optInt("version", 1);
        if (version != 1 && version != VERSION)
            throw new IllegalArgumentException("Backup version");
        if (version == VERSION
                && (!KDF.equals(envelope.optString("kdf"))
                        || envelope.optInt("iterations", 0) != ITERATIONS))
            throw new IllegalArgumentException("KDF metadata");
        Cipher cipher =
                BackupCrypto.cipher(
                        Cipher.DECRYPT_MODE,
                        password,
                        Base64.decode(envelope.getString("salt"), 2),
                        Base64.decode(envelope.getString("iv"), 2),
                        version == 1 ? 120000 : ITERATIONS);
        if (version == VERSION) cipher.updateAAD(header());
        return new JSONObject(
                new String(cipher.doFinal(Base64.decode(envelope.getString("data"), 2)), "UTF-8"));
    }

    private static byte[] header() throws Exception {
        return ("QGB|" + VERSION + "|" + KDF + "|" + ITERATIONS).getBytes("UTF-8");
    }

    private BackupEnvelope() {}
}
