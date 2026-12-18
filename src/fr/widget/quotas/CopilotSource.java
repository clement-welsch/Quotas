package fr.widget.quotas;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;

import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

final class CopilotSource {
    private static final int MAX_BYTES = 2 * 1024 * 1024;

    private CopilotSource() {}

    static boolean validLogin(String value) {
        return value.matches("[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?");
    }

    static boolean validToken(String value) {
        return value.matches("github_pat_[A-Za-z0-9_]{20,220}");
    }

    static Double read(String login, String token, YearMonth month) throws Exception {
        if (!validLogin(login) || !validToken(token)) throw new IOException("Invalid local credentials");
        URL url = new URL("https://api.github.com/users/" + login + "/settings/billing/ai_credit/usage"
                + "?year=" + month.getYear() + "&month=" + month.getMonthValue());
        HttpsURLConnection http = (HttpsURLConnection) url.openConnection();
        try {
            http.setInstanceFollowRedirects(false);
            http.setUseCaches(false);
            http.setConnectTimeout(10_000);
            http.setReadTimeout(10_000);
            http.setRequestProperty("Accept", "application/vnd.github+json");
            http.setRequestProperty("X-GitHub-Api-Version", "2026-03-10");
            http.setRequestProperty("Authorization", "Bearer " + token);
            int status = http.getResponseCode();
            if (status == 429 || (status == 403 && ("0".equals(http.getHeaderField("X-RateLimit-Remaining"))
                    || http.getHeaderField("Retry-After") != null))) throw new IOException("Rate limited");
            if (status == 401 || status == 403 || status == 404) throw new AccessDenied();
            if (status != 200 || http.getHeaderField("Link") != null) throw new IOException("Unavailable report");
            try (InputStream input = http.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    if (out.size() + n > MAX_BYTES || Thread.currentThread().isInterrupted()) {
                        throw new IOException("Incomplete report");
                    }
                    out.write(buffer, 0, n);
                }
                return CopilotUsage.decode(new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8)), login, month);
            }
        } finally {
            http.disconnect();
        }
    }

    static final class AccessDenied extends IOException {}
}
