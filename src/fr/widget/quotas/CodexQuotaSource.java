package fr.widget.quotas;

import org.json.JSONObject;

final class CodexQuotaSource {
    private CodexQuotaSource() {}

    static JSONObject account(CodexClient client, boolean refreshToken) throws Exception {
        return client.request("account/read", new JSONObject().put("refreshToken", refreshToken));
    }

    static JSONObject read(CodexClient client) throws Exception {
        return client.request("account/rateLimits/read", new JSONObject());
    }
}
