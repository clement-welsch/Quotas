package fr.widget.quotas;

public final class CodexLoginProtocolTest {
    public static void main(String[] args) {
        check(CodexLoginProtocol.officialPage("https://auth.openai.com/codex/device"));
        check(!CodexLoginProtocol.officialPage("http://auth.openai.com/codex/device"));
        check(!CodexLoginProtocol.officialPage("https://auth.openai.com:443/codex/device"));
        check(!CodexLoginProtocol.officialPage("https://auth.openai.com/codex/device?extra=value"));
        check(!CodexLoginProtocol.officialPage("https://example.com/codex/device"));
        check(!CodexLoginProtocol.officialPage("https://auth.openai.com/codex/device#fragment"));
        check(!CodexLoginProtocol.officialPage(null));
        check("aB09Cd01".equals(CodexLoginProtocol.clipboardText("aB09-Cd01")));
        check("00001234".equals(CodexLoginProtocol.clipboardText("0000-1234")));
        check("ABCD1234".equals(CodexLoginProtocol.clipboardText("ABCD1234")));
        check("ABC-12345".equals(CodexLoginProtocol.clipboardText("ABC-12345")));
        check("ABCD-EF-G".equals(CodexLoginProtocol.clipboardText("ABCD-EF-G")));
        check("ABCD EFGH".equals(CodexLoginProtocol.clipboardText("ABCD EFGH")));
        check(CodexLoginProtocol.mayRecover(true, true, true));
        check(!CodexLoginProtocol.mayRecover(false, true, true));
        check(!CodexLoginProtocol.mayRecover(true, false, true));
        check(!CodexLoginProtocol.mayRecover(true, true, false));
        String marker = "must-not-appear";
        check(CodexLoginProtocol.failure("device auth timed out after 15 minutes") == CodexLoginProtocol.Failure.CODE_TIMEOUT);
        check(CodexLoginProtocol.failure("device code exchange failed: " + marker) == CodexLoginProtocol.Failure.SESSION_EXCHANGE);
        check(CodexLoginProtocol.failure("device auth failed with status " + marker) == CodexLoginProtocol.Failure.HTTP_STATUS);
        check(CodexLoginProtocol.failure("error sending request for url (" + marker + ")") == CodexLoginProtocol.Failure.TRANSPORT);
        check(CodexLoginProtocol.failure("error decoding response body: " + marker) == CodexLoginProtocol.Failure.DECODING);
        check(CodexLoginProtocol.failure("persist task failed: " + marker) == CodexLoginProtocol.Failure.PERSISTENCE);
        check(CodexLoginProtocol.failure("Permission denied (os error 13)") == CodexLoginProtocol.Failure.STORAGE);
        check(CodexLoginProtocol.failure("Login was not completed") == CodexLoginProtocol.Failure.CANCELLED);
        check(CodexLoginProtocol.failure("account changed before sign-in completed") == CodexLoginProtocol.Failure.ACCOUNT_CHANGED);
        check(CodexLoginProtocol.failure(null) == CodexLoginProtocol.Failure.UNKNOWN);
        check(!CodexLoginProtocol.failure(marker).name().contains(marker));
        check(CodexLoginProtocol.failure("opaque " + marker) == CodexLoginProtocol.Failure.UNKNOWN);
        System.out.println("27 Codex sign-in protocol checks passed");
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError("Codex sign-in protocol expectation failed");
    }
}
