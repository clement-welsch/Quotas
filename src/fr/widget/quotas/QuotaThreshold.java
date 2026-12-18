package fr.widget.quotas;

final class QuotaThreshold {
    static final int FIVE_HOUR_MINUTES = 5 * 60;
    static final int WEEK_MINUTES = 7 * 24 * 60;

    private QuotaThreshold() {}

    static boolean supported(int minutes) {
        return minutes == FIVE_HOUR_MINUTES || minutes == WEEK_MINUTES;
    }

    static boolean shouldNotify(QuotaMetric metric, long observedAt, long now, long lastAlertedReset,
                                int thresholdPercent) {
        if (thresholdPercent < 1 || thresholdPercent > 99 || !supported(metric.windowMinutes) || metric.unit != QuotaMetric.Unit.PERCENT
                || QuotaTiming.stale(observedAt, now) || metric.resetMillis <= now
                || metric.resetMillis <= lastAlertedReset || observedAt < lastAlertedReset) return false;
        Integer remaining = metric.remainingPercent();
        return remaining != null && remaining < thresholdPercent;
    }
}
