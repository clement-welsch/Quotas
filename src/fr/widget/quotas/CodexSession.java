package fr.widget.quotas;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

final class CodexSession {
    // The pinned App Server wraps the upstream usage HTTP status in a JSON-RPC
    // internal error. Match only its 401 status, never the text inside the body.
    private static final Pattern USAGE_UNAUTHORIZED = Pattern.compile(
            "^failed to fetch codex rate limits: GET https://[^\\s]+/(?:wham/usage|api/codex/usage)"
                    + " failed: 401 Unauthorized; content-type=");

    private CodexSession() {}

    static boolean hasChatGptAccount(JSONObject result) throws JSONException {
        if (result.isNull("account") && Boolean.TRUE.equals(result.opt("requiresOpenaiAuth"))) {
            return false;
        }
        JSONObject account = result.getJSONObject("account");
        String type = account.getString("type");
        if ("chatgpt".equals(type)) return true;
        if ("apiKey".equals(type) || "amazonBedrock".equals(type) || "gcp".equals(type)) return false;
        throw new JSONException("Unknown Codex account type");
    }

    static boolean isUnauthorizedQuotaRead(String method, int code, String message) {
        if (!"account/rateLimits/read".equals(method) || message == null) return false;
        // Codex 0.174.0 can reject the usage request before making any HTTP call.
        // Match its fixed account errors only, not arbitrary invalid_request text.
        if (code == -32600) {
            return "codex account authentication required to read rate limits".equals(message)
                    || "chatgpt authentication required to read rate limits".equals(message);
        }
        return code == -32603 && USAGE_UNAUTHORIZED.matcher(message).lookingAt();
    }

    static String accountScope(JSONObject result) throws JSONException {
        if (!hasChatGptAccount(result) || result.isNull("userId")) return null;
        String id = result.getString("userId");
        if (id.isEmpty()) return null;
        JSONObject account = result.getJSONObject("account");
        String workspace = account.isNull("workspaceName") ? "" : account.getString("workspaceName");
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((id + "\n" + workspace).getBytes(StandardCharsets.UTF_8));
            // Store only an opaque comparison key, never the ID, workspace name, or email.
            StringBuilder key = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                key.append(Character.forDigit((b & 0xf0) >>> 4, 16));
                key.append(Character.forDigit(b & 0x0f, 16));
            }
            return key.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static String archiveScope(JSONObject identity, JSONObject usage) throws JSONException {
        if (!hasChatGptAccount(identity)) return null;
        Object user = identity.opt("userId");
        Object account = usage.opt("accountId");
        if (!(user instanceof String) || !(account instanceof String)) return null;
        String userId = (String) user;
        String accountId = (String) account;
        if (userId.trim().isEmpty() || accountId.trim().isEmpty()
                || userId.length() > 256 || accountId.length() > 256) return null;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(("archive-v1:" + userId.length() + ":" + userId + accountId)
                            .getBytes(StandardCharsets.UTF_8));
            StringBuilder key = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                key.append(Character.forDigit((b & 0xf0) >>> 4, 16));
                key.append(Character.forDigit(b & 0x0f, 16));
            }
            return key.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static String historyForScope(String previousScope, String currentScope, String history) {
        return sameScope(previousScope, currentScope) ? history : "[]";
    }

    static boolean sameScope(String previous, String current) {
        return previous != null && previous.equals(current);
    }

    interface AccountCheck {
        JSONObject read(boolean refreshToken) throws Exception;
    }

    interface QuotaRead {
        JSONObject read() throws Exception;
    }

    static final class Reading {
        final JSONObject usage;
        final String scope;
        final String archiveScope;

        Reading(JSONObject usage, JSONObject identity) throws JSONException {
            this.usage = usage;
            this.scope = accountScope(identity);
            this.archiveScope = CodexSession.archiveScope(identity, usage);
        }
    }

    static Reading readWithRecovery(AccountCheck account, QuotaRead usage) throws Exception {
        JSONObject identity = account.read(false);
        if (!hasChatGptAccount(identity)) return null;
        try {
            return new Reading(usage.read(), identity);
        } catch (Unauthorized first) {
            // Let the official client refresh credentials once. Never treat a transient
            // error during recovery as an invalid session.
            identity = account.read(true);
            if (!hasChatGptAccount(identity)) return null;
            return new Reading(usage.read(), identity);
        }
    }

    static QuotaSnapshot snapshot(List<QuotaMetric> windows, boolean connected, boolean reconnectRequired,
                                 boolean refreshing, boolean failed, long observedAt) {
        return snapshot(windows, connected, reconnectRequired, refreshing, failed, observedAt,
                QuotaSnapshot.FailureReason.UNKNOWN);
    }

    static QuotaSnapshot snapshot(List<QuotaMetric> windows, boolean connected, boolean reconnectRequired,
                                 boolean refreshing, boolean failed, long observedAt,
                                 QuotaSnapshot.FailureReason reason) {
        if (reconnectRequired) {
            return new QuotaSnapshot(Collections.emptyList(), QuotaSnapshot.State.RECONNECT_REQUIRED,
                    0, QuotaSnapshot.Compact.IN_ORDER);
        }
        if (!connected) {
            return new QuotaSnapshot(Collections.emptyList(), QuotaSnapshot.State.DISCONNECTED,
                    0, QuotaSnapshot.Compact.IN_ORDER);
        }
        QuotaSnapshot.State state = refreshing ? QuotaSnapshot.State.REFRESHING
                : failed ? QuotaSnapshot.State.FAILED
                : observedAt == 0 ? QuotaSnapshot.State.PENDING : QuotaSnapshot.State.READY;
        return new QuotaSnapshot(windows, state, observedAt, QuotaSnapshot.Compact.IN_ORDER, reason);
    }

    static final class Unauthorized extends IOException {
        private static final long serialVersionUID = 1L;
        Unauthorized() {
            super("Codex usage authentication rejected");
        }
    }
}
