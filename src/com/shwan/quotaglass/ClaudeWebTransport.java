package com.shwan.quotaglass;

import com.shwan.quotaglass.data.ClaudeWebParser;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;

/** Fixed HTTPS origin, no redirects, bounded response, never logs cookies. */
final class ClaudeWebTransport {

    static final class HttpStatus extends Exception {

        private static final long serialVersionUID = 1L;

        final int code;

        HttpStatus(int code) {
            this.code = code;
        }
    }

    static String organizations(String cookie) throws Exception {
        return get("https://claude.ai/api/organizations", cookie);
    }

    static String usage(String org, String cookie) throws Exception {
        if (org == null
                || !org.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))
            throw new IllegalArgumentException("invalid organization");
        return get("https://claude.ai/api/organizations/" + org + "/usage", cookie);
    }

    private static String get(String address, String cookie) throws Exception {
        if (cookie == null || !cookie.equals(ClaudeWebParser.sessionCookie(cookie)))
            throw new IllegalArgumentException("invalid session cookie");
        HttpURLConnection c = (HttpURLConnection) new URI(address).toURL().openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(15000);
        c.setReadTimeout(15000);
        c.setRequestMethod("GET");
        c.setRequestProperty("Cookie", cookie);
        c.setRequestProperty("Accept", "application/json");
        c.setUseCaches(false);
        try {
            int status = c.getResponseCode();
            if (status != 200) throw new HttpStatus(status);
            try (InputStream in = c.getInputStream();
                    ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] b = new byte[4096];
                int n;
                while ((n = in.read(b)) != -1) {
                    if (out.size() + n > 262144)
                        throw new IllegalArgumentException("response too large");
                    out.write(b, 0, n);
                }
                return out.toString("UTF-8");
            }
        } finally {
            c.disconnect();
        }
    }

    private ClaudeWebTransport() {}
}
