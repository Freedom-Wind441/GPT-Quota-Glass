package com.shwan.quotaglass;

import java.security.*;
import java.security.cert.Certificate;
import java.io.*;
import java.util.*;

/** JCA fixture only: not AndroidKeyStore validation. AES/GCM itself is production JCE. */
public final class HostSafety {
    public static class Provider extends java.security.Provider {
        public Provider() {
            super("AuditKeyStore", 1.0, "test only");
            put("KeyStore.AndroidKeyStore", Keys.class.getName());
        }
    }

    public static class Keys extends KeyStoreSpi {
        public Key engineGetKey(String a, char[] p) {
            return new javax.crypto.spec.SecretKeySpec(new byte[16], "AES");
        }

        public Certificate[] engineGetCertificateChain(String a) {
            return null;
        }

        public Certificate engineGetCertificate(String a) {
            return null;
        }

        public Date engineGetCreationDate(String a) {
            return new Date();
        }

        public void engineSetKeyEntry(String a, Key k, char[] p, Certificate[] c) {}

        public void engineSetKeyEntry(String a, byte[] k, Certificate[] c) {}

        public void engineSetCertificateEntry(String a, Certificate c) {}

        public void engineDeleteEntry(String a) {}

        public Enumeration<String> engineAliases() {
            return Collections.enumeration(Arrays.asList("quota_session_v010"));
        }

        public boolean engineContainsAlias(String a) {
            return true;
        }

        public int engineSize() {
            return 1;
        }

        public boolean engineIsKeyEntry(String a) {
            return true;
        }

        public boolean engineIsCertificateEntry(String a) {
            return false;
        }

        public String engineGetCertificateAlias(Certificate c) {
            return null;
        }

        public void engineStore(OutputStream s, char[] p) {}

        public void engineLoad(InputStream s, char[] p) {}
    }

    public static void main(String[] args) throws Exception {
        Security.addProvider(new Provider());
        String name = args.length > 0 ? "AccountBaselineRegression" : "SafetyRegression";
        ((android.app.Instrumentation) Class.forName("com.shwan.quotaglass." + name).newInstance())
                .onStart();
        System.out.println("EVIDENCE LEVEL: host fixtures, NOT Android execution or real account.");
    }
}
