package fr.widget.quotas;

import java.net.URI;

/** Only fixed labels leave the app-server adapter. Never retain its raw error. */
final class CodexLoginProtocol {
    private CodexLoginProtocol() {}

    // Only the clipboard uses the compact form. Leave unfamiliar formats untouched.
    static String clipboardText(String displayedCode) {
        if (!displayedCode.matches("[A-Za-z0-9]{4}-[A-Za-z0-9]{4}")) return displayedCode;
        return displayedCode.substring(0, 4) + displayedCode.substring(5);
    }

    static boolean officialPage(String url) {
        try {
            URI uri = URI.create(url);
            return "https".equals(uri.getScheme()) && "auth.openai.com".equals(uri.getRawAuthority())
                    && "/codex/device".equals(uri.getRawPath())
                    && uri.getRawQuery() == null && uri.getRawFragment() == null;
        } catch (IllegalArgumentException | NullPointerException ignored) {
            return false;
        }
    }

    static boolean mayRecover(boolean timedOut, boolean originallyEmpty, boolean persisted) {
        return timedOut && originallyEmpty && persisted;
    }

    enum Failure { UNKNOWN, CODE_TIMEOUT, CANCELLED, ACCOUNT_CHANGED, SESSION_EXCHANGE, HTTP_STATUS, TRANSPORT, DECODING, PERSISTENCE, STORAGE }

    static Failure failure(String providerError) {
        if (providerError == null) return Failure.UNKNOWN;
        if (providerError.startsWith("device auth timed out")) {
            return Failure.CODE_TIMEOUT;
        }
        if ("Login was not completed".equals(providerError)) {
            return Failure.CANCELLED;
        }
        if ("account changed before sign-in completed".equals(providerError)) {
            return Failure.ACCOUNT_CHANGED;
        }
        if (providerError.startsWith("device code exchange failed:")) {
            return Failure.SESSION_EXCHANGE;
        }
        if (providerError.startsWith("device auth failed with status ")) {
            return Failure.HTTP_STATUS;
        }
        if (providerError.startsWith("error sending request")
                || providerError.startsWith("error trying to connect")
                || providerError.startsWith("tcp connect error")
                || providerError.startsWith("dns error")) {
            return Failure.TRANSPORT;
        }
        if (providerError.startsWith("error decoding response body")) {
            return Failure.DECODING;
        }
        if (providerError.startsWith("persist task failed:")) {
            return Failure.PERSISTENCE;
        }
        if ("Permission denied (os error 13)".equals(providerError)
                || "Read-only file system (os error 30)".equals(providerError)
                || "No space left on device (os error 28)".equals(providerError)) {
            return Failure.STORAGE;
        }
        return Failure.UNKNOWN;
    }
}
