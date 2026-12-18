package fr.widget.quotas;

import java.util.IllegalFormatConversionException;

public final class LoginStartupTest {
    private static int cases;

    public static void main(String[] args) {
        check(LoginStartup.definitelyOffline(true, false, null), "airplane mode with no default network");
        check(LoginStartup.definitelyOffline(true, true, false), "default network has no internet capability");
        check(!LoginStartup.definitelyOffline(true, true, true), "usable Wi-Fi must keep engine path");
        check(!LoginStartup.definitelyOffline(true, true, null), "changing network is unknown");
        check(!LoginStartup.definitelyOffline(false, false, null), "missing state is not known offline");
        check(!LoginStartup.definitelyOffline(false, true, false), "unchecked state is not decisive");

        String fallback = "no confirmed session";
        check(fallback.equals(LoginStartup.diagnostic(fallback, () -> null)), "missing details");
        check(fallback.equals(LoginStartup.diagnostic(fallback, () -> "")), "empty details");
        check(fallback.equals(LoginStartup.diagnostic(fallback, () -> {
            throw new IllegalFormatConversionException('d', String.class);
        })), "formatting failure still shows local diagnostic");
        check(fallback.equals(LoginStartup.diagnostic(fallback, () -> {
            throw new IllegalStateException("private test fixture must not be surfaced");
        })), "engine diagnostic exceptions do not leak messages or hide failure");
        check("engine details".equals(LoginStartup.diagnostic(fallback, () -> "engine details")),
                "keeps valid diagnostics");
        System.out.println(cases + " login startup tests passed");
    }

    private static void check(boolean valid, String reason) {
        if (!valid) throw new AssertionError(reason);
        cases++;
    }
}
