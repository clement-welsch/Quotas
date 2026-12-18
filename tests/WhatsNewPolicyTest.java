package fr.widget.quotas;

public final class WhatsNewPolicyTest {
    public static void main(String[] args) {
        check(true, false, 10, 10, 0, WhatsNewPolicy.Decision.BASELINE);
        check(true, true, 10, 10, 0, WhatsNewPolicy.Decision.BASELINE);
        check(true, false, 10, 20, 0, WhatsNewPolicy.Decision.SHOW);
        check(true, false, 10, 20, WhatsNewPolicy.CONTENT_REVISION, WhatsNewPolicy.Decision.SKIP);
        check(true, false, 10, 30, WhatsNewPolicy.CONTENT_REVISION, WhatsNewPolicy.Decision.SKIP);
        check(true, false, 10, 30, WhatsNewPolicy.CONTENT_REVISION + 1, WhatsNewPolicy.Decision.SKIP);
        check(false, false, 10, 20, 0, WhatsNewPolicy.Decision.SKIP);
        check(true, true, 10, 20, 0, WhatsNewPolicy.Decision.SKIP);
        check(true, false, 0, 0, 0, WhatsNewPolicy.Decision.SKIP);
        check(true, false, 10, 5, 0, WhatsNewPolicy.Decision.SKIP);
        // Use the same Intent metadata for fresh, restored and warm launcher entries.
        boolean launcher = WhatsNewPolicy.isLauncherRoute(true, true, false, false);
        check(launcher, true, 10, 20, 0, WhatsNewPolicy.Decision.SKIP);
        check(launcher, false, 10, 20, 0, WhatsNewPolicy.Decision.SHOW);
        check(WhatsNewPolicy.isLauncherRoute(true, true, false, true), false,
                10, 20, 0, WhatsNewPolicy.Decision.SKIP);
        check(WhatsNewPolicy.isLauncherRoute(false, false, false, false), false,
                10, 20, 0, WhatsNewPolicy.Decision.SKIP);
        check(WhatsNewPolicy.isLauncherRoute(true, true, true, false), false,
                10, 20, 0, WhatsNewPolicy.Decision.SKIP);
        System.out.println("What's new policy tests passed");
    }

    private static void check(boolean launcher, boolean blocked, long installed, long updated,
            int seen, WhatsNewPolicy.Decision expected) {
        WhatsNewPolicy.Decision result = WhatsNewPolicy.decide(launcher, blocked, installed, updated, seen);
        if (result != expected) throw new AssertionError("Expected " + expected + ", got " + result);
    }
}
