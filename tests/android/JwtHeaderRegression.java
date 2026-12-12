package com.shwan.quotaglass;

import java.net.*;
import java.io.*;

/** Synthetic JWT only. Tests the existing account-header contract, not server acceptance. */
public final class JwtHeaderRegression {
    public static void main(String[] args) throws Exception {
        final String[] header = {null};
        URL.setURLStreamHandlerFactory(
                p ->
                        p.equals("https")
                                ? new URLStreamHandler() {
                                    protected URLConnection openConnection(URL u) {
                                        return new SafetyRegression.Connection(u) {
                                            public int getResponseCode() {
                                                header[0] =
                                                        getRequestProperty("ChatGPT-Account-Id");
                                                return 200;
                                            }
                                        };
                                    }
                                }
                                : null);
        SafetyRegression.body = "{}";
        String claims =
                "{\"https://api.openai.com/auth\":{\"chatgpt_account_id\":\"synthetic-account-B\"}}";
        String jwt =
                "e30."
                        + java.util.Base64.getUrlEncoder()
                                .withoutPadding()
                                .encodeToString(claims.getBytes("UTF-8"))
                        + ".synthetic-signature";
        QueryClient.get("/backend-api/codex/usage", jwt);
        if (!"synthetic-account-B".equals(header[0]))
            throw new AssertionError(
                    "JWT account header absent; expected synthetic-account-B, actual=" + header[0]);
        System.out.println(
                "PASS JWT account header parsed; fixture only, not real server acceptance");
    }
}
