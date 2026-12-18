package fr.widget.quotas;

final class WhatsNewPolicy {
    // Change this only when publishing materially different release notes. Do not use the APK build number.
    static final int CONTENT_REVISION = 1;

    enum Decision { SKIP, BASELINE, SHOW }

    private WhatsNewPolicy() {}

    static boolean isLauncherRoute(boolean mainAction, boolean launcherCategory, boolean hasData,
            boolean hasWidgetId) {
        return mainAction && launcherCategory && !hasData && !hasWidgetId;
    }

    static Decision decide(boolean launcherEntry, boolean overlayBusy, long installedAt,
            long updatedAt, int seenRevision) {
        if (!launcherEntry || installedAt <= 0 || updatedAt < installedAt
                || seenRevision >= CONTENT_REVISION) return Decision.SKIP;
        if (updatedAt == installedAt) return Decision.BASELINE;
        return overlayBusy ? Decision.SKIP : Decision.SHOW;
    }
}
