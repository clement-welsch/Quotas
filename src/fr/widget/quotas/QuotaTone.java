package fr.widget.quotas;

/** Shared visual thresholds for remaining percentages, independent of alert preferences. */
enum QuotaTone {
    MUTED, NORMAL, ATTENTION, CRITICAL, DEPLETED;

    static QuotaTone forRemaining(Integer remaining) {
        if (remaining == null || remaining < 0 || remaining > 100) return MUTED;
        if (remaining == 0) return DEPLETED;
        if (remaining < 20) return CRITICAL;
        if (remaining < 50) return ATTENTION;
        return NORMAL;
    }
}
