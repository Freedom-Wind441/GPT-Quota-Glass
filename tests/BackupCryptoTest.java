package com.shwan.quotaglass;

import javax.crypto.Cipher;
import java.util.Arrays;

public class BackupCryptoTest {
    public static void main(String[] args) throws Exception {
        byte[] salt = new byte[16],
                iv = new byte[12],
                data = "private account session and config".getBytes("UTF-8");
        byte[] encrypted =
                BackupCrypto.cipher(Cipher.ENCRYPT_MODE, "test-password", salt, iv).doFinal(data);
        if (!Arrays.equals(
                data,
                BackupCrypto.cipher(Cipher.DECRYPT_MODE, "test-password", salt, iv)
                        .doFinal(encrypted))) throw new AssertionError();
        try {
            BackupCrypto.cipher(Cipher.DECRYPT_MODE, "wrong-password", salt, iv).doFinal(encrypted);
            throw new AssertionError();
        } catch (javax.crypto.AEADBadTagException expected) {
        }
        encrypted[0] ^= 1;
        try {
            BackupCrypto.cipher(Cipher.DECRYPT_MODE, "test-password", salt, iv).doFinal(encrypted);
            throw new AssertionError();
        } catch (javax.crypto.AEADBadTagException expected) {
        }
        System.out.println("PASS backup crypto: roundtrip, wrong password, tamper rejection");
    }
}
