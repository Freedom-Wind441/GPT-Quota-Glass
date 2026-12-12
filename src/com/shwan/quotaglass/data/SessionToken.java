package com.shwan.quotaglass.data;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Syntax and required claims only; remote query success remains the authentication authority. */
public final class SessionToken {

    public static boolean wellFormed(String token) {
        if (token == null
                || token.length() < 20
                || token.length() > 16000
                || !token.matches("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")) return false;
        try {
            String[] parts = token.split("\\.");
            JSONObject header =
                    new JSONObject(
                            new String(
                                    Base64.getUrlDecoder().decode(parts[0]),
                                    StandardCharsets.UTF_8));
            JSONObject claims =
                    new JSONObject(
                            new String(
                                    Base64.getUrlDecoder().decode(parts[1]),
                                    StandardCharsets.UTF_8));
            String algorithm = header.optString("alg");
            return !algorithm.isEmpty()
                    && !"none".equalsIgnoreCase(algorithm)
                    && !claims.optString("sub").isEmpty()
                    && claims.optLong("exp", 0) > 0;
        } catch (Exception invalid) {
            return false;
        }
    }

    private SessionToken() {}
}
