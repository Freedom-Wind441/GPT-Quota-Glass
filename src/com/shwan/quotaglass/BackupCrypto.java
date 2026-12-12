package com.shwan.quotaglass;

import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

final class BackupCrypto {

    static Cipher cipher(int mode, String password, byte[] salt, byte[] iv) throws Exception {
        return cipher(mode, password, salt, iv, 120000);
    }

    static Cipher cipher(int mode, String password, byte[] salt, byte[] iv, int iterations)
            throws Exception {
        if (iterations < 120000 || iterations > 2000000)
            throw new IllegalArgumentException("KDF work factor");
        if (salt.length != 16 || iv.length != 12) throw new Exception("invalid envelope");
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
        byte[] key =
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                        .generateSecret(spec)
                        .getEncoded();
        spec.clearPassword();
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        Arrays.fill(key, (byte) 0);
        return c;
    }
}
