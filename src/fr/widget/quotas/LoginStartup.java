package fr.widget.quotas;

import java.util.function.Supplier;

/** Pure decisions used by the sign-in entry and by its best-effort local diagnostic. */
final class LoginStartup {
    private LoginStartup() {}

    static boolean definitelyOffline(boolean observed, boolean defaultNetwork, Boolean hasInternet) {
        return observed && (!defaultNetwork || Boolean.FALSE.equals(hasInternet));
    }

    static String diagnostic(String fallback, Supplier<String> read) {
        try {
            String result = read.get();
            if (result != null && !result.isEmpty()) return result;
        } catch (RuntimeException unavailable) {
            // Diagnostics must not block a failure screen. Never include exception messages.
        }
        return fallback;
    }
}
