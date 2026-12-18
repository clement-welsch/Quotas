package fr.widget.quotas;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class CodexSessionTest {
    private static int checks;
    private static final String METHOD = "account/rateLimits/read";
    private static final String NO_CODEX_AUTH = "codex account authentication required to read rate limits";
    private static final String NO_CHATGPT_AUTH = "chatgpt authentication required to read rate limits";
    private static final String USAGE = "failed to fetch codex rate limits: GET https://chatgpt.com/backend-api/wham/usage";
    private static final String AUTH = " failed: 401 Unauthorized; content-type=application/json; body={}";

    private static void check(boolean value, String test) {
        checks++;
        if (!value) throw new AssertionError(test);
    }

    public static void main(String[] args) throws Exception {
        check(CodexSession.isUnauthorizedQuotaRead(METHOD, -32600, NO_CODEX_AUTH), "engine has no active auth");
        check(CodexSession.isUnauthorizedQuotaRead(METHOD, -32600, NO_CHATGPT_AUTH), "engine requires ChatGPT auth");
        check(!CodexSession.isUnauthorizedQuotaRead(METHOD, -32603, NO_CODEX_AUTH), "auth text with wrong code");
        check(!CodexSession.isUnauthorizedQuotaRead("account/read", -32600, NO_CODEX_AUTH), "auth text with wrong method");
        check(!CodexSession.isUnauthorizedQuotaRead(METHOD, -32600, "Invalid request: " + NO_CODEX_AUTH),
                "nested invalid-request text is not auth");
        check(!CodexSession.isUnauthorizedQuotaRead(METHOD, -32600, "Not initialized"),
                "ordinary invalid request is not auth");
        check(!CodexSession.isUnauthorizedQuotaRead(METHOD, -32600, null), "missing error message is not auth");
        check(CodexSession.isUnauthorizedQuotaRead(METHOD, -32603, USAGE + AUTH), "upstream 401");
        check(CodexSession.isUnauthorizedQuotaRead(METHOD, -32603,
                USAGE.replace("/wham/usage", "/api/codex/usage") + AUTH), "alternate usage path");
        check(!CodexSession.isUnauthorizedQuotaRead("account/read", -32603, USAGE + AUTH), "wrong RPC");
        check(!CodexSession.isUnauthorizedQuotaRead(METHOD, -32600, USAGE + AUTH), "wrong RPC code");
        check(!CodexSession.isUnauthorizedQuotaRead(METHOD, -32603, USAGE + " timed out"), "network error");
        check(!CodexSession.isUnauthorizedQuotaRead(METHOD, -32603, USAGE
                + " failed: 403 Forbidden; content-type=application/json; body=401 Unauthorized"), "forbidden not auth");
        check(!CodexSession.isUnauthorizedQuotaRead(METHOD, -32603, USAGE
                + " failed: 503 Service Unavailable; content-type=text/plain; body=" + USAGE + AUTH),
                "ignore status-looking text in body");
        check(!CodexSession.isUnauthorizedQuotaRead(METHOD, -32603, USAGE + " failed: 429 Too Many Requests"),
                "rate limit not auth");
        check(!CodexSession.hasChatGptAccount(new JSONObject().put("requiresOpenaiAuth", true)),
                "optional absent account needs login");
        check(!CodexSession.hasChatGptAccount(new JSONObject().put("requiresOpenaiAuth", true)
                .put("account", JSONObject.NULL)), "explicit null account");
        JSONObject account = new JSONObject().put("account", new JSONObject().put("type", "chatgpt"))
                .put("userId", "test-user");
        check(CodexSession.hasChatGptAccount(account), "ChatGPT account exists");
        String scope = CodexSession.accountScope(account);
        check(scope != null && !scope.contains("test-user") && CodexSession.sameScope(scope,
                CodexSession.accountScope(new JSONObject(account.toString()))), "same account keeps history");
        check(!CodexSession.sameScope(scope, CodexSession.accountScope(
                new JSONObject(account.toString()).put("userId", "different-user"))),
                "different user never inherits history");
        check(!CodexSession.sameScope(scope, CodexSession.accountScope(
                new JSONObject(account.toString()).put("userId", JSONObject.NULL)))
                && !CodexSession.sameScope(null, null), "missing identity never authorizes reuse");
        String oldSamples = "[[123,9]]";
        check(oldSamples.equals(CodexSession.historyForScope(scope, scope, oldSamples)),
                "verified same identity can extend history");
        check("[]".equals(CodexSession.historyForScope(scope, null, oldSamples)),
                "missing current identity starts an isolated history");
        check("[]".equals(CodexSession.historyForScope(null, scope, oldSamples)),
                "legacy unknown samples cannot be attributed later");
        check("[]".equals(CodexSession.historyForScope(scope, "different-scope", oldSamples)),
                "account replacement cannot inherit samples");
        JSONObject usageA = new JSONObject().put("accountId", "workspace-a");
        JSONObject usageB = new JSONObject().put("accountId", "workspace-b");
        String archiveA = CodexSession.archiveScope(account, usageA);
        check(archiveA != null && archiveA.matches("[0-9a-f]{64}"), "opaque verified archive scope");
        check(archiveA.equals(CodexSession.archiveScope(account, usageA)), "same user and stable workspace restore");
        check(!archiveA.equals(CodexSession.archiveScope(account, usageB)), "different workspace never restores");
        check(!archiveA.equals(CodexSession.archiveScope(
                new JSONObject(account.toString()).put("userId", "different-user"), usageA)),
                "different user never restores");
        check(CodexSession.archiveScope(account, new JSONObject()) == null, "missing account ID fails closed");
        check(CodexSession.archiveScope(new JSONObject(account.toString()).put("userId", JSONObject.NULL),
                usageA) == null, "missing user ID fails closed");
        JSONObject anotherWorkspace = new JSONObject(account.toString());
        anotherWorkspace.getJSONObject("account").put("workspaceName", "different workspace");
        check(!CodexSession.sameScope(scope, CodexSession.accountScope(anotherWorkspace)), "known workspace differs");
        try {
            CodexSession.hasChatGptAccount(new JSONObject());
            throw new AssertionError("malformed status");
        } catch (JSONException expected) { checks++; }

        QuotaMetric metric = new QuotaMetric("weekly", 10080, 0.0, 100.0,
                QuotaMetric.Unit.PERCENT, QuotaMetric.Direction.REMAINING, 0);
        List<QuotaMetric> values = Collections.singletonList(metric);
        QuotaSnapshot failed = CodexSession.snapshot(values, true, false, false, true, 42);
        check(failed.state == QuotaSnapshot.State.FAILED && failed.observedAt == 42
                && failed.rows(true).get(0).remainingPercent() == 0, "offline retains true zero and timestamp");
        QuotaSnapshot disconnected = CodexSession.snapshot(values, false, false, true, true, 42);
        check(disconnected.state == QuotaSnapshot.State.DISCONNECTED && disconnected.observedAt == 0
                && disconnected.rows(true).isEmpty() && disconnected.rows(false).isEmpty(), "signed-out snapshot never exposes cached readings");
        QuotaSnapshot expired = CodexSession.snapshot(values, true, true, true, true, 42);
        check(expired.state == QuotaSnapshot.State.RECONNECT_REQUIRED && expired.observedAt == 0
                && expired.rows(true).isEmpty() && expired.rows(false).isEmpty(), "hide cache in both layouts");

        List<Boolean> accountChecks = new ArrayList<>();
        int[] reads = {0};
        JSONObject data = new JSONObject();
        CodexSession.Reading actual = CodexSession.readWithRecovery(refresh -> {
            accountChecks.add(refresh);
            return account;
        }, () -> {
            if (++reads[0] == 1) throw new CodexSession.Unauthorized();
            return data;
        });
        check(actual.usage == data && scope.equals(actual.scope) && reads[0] == 2 && accountChecks.equals(Arrays.asList(false, true)),
                "refresh once before prompting");
        accountChecks.clear();
        try {
            CodexSession.readWithRecovery(refresh -> {
                accountChecks.add(refresh);
                return account;
            }, () -> {
                if (CodexSession.isUnauthorizedQuotaRead(METHOD, -32600, NO_CODEX_AUTH)) {
                    throw new CodexSession.Unauthorized();
                }
                return data;
            });
            throw new AssertionError("second unauthorized must propagate");
        } catch (CodexSession.Unauthorized expected) {
            check(accountChecks.equals(Arrays.asList(false, true)), "no loop after second rejection");
        }
        check(CodexSession.readWithRecovery(refresh -> new JSONObject().put("requiresOpenaiAuth", true), () -> {
            throw new AssertionError("don't read without an account");
        }) == null, "missing account");
        try {
            CodexSession.readWithRecovery(refresh -> {
                if (refresh) throw new IOException("timeout");
                return account;
            }, () -> { throw new CodexSession.Unauthorized(); });
            throw new AssertionError("recovery timeout must propagate");
        } catch (IOException expected) {
            check(!(expected instanceof CodexSession.Unauthorized), "transient recovery is not sign-out");
        }
        System.out.println("Codex session: " + checks + " checks passed");
    }
}
