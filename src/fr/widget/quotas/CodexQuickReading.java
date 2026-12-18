package fr.widget.quotas;

final class CodexQuickReading {
    enum Status { DISCONNECTED, NO_READING, CURRENT, CACHED }

    final Integer fiveHourPercent;
    final Integer weeklyPercent;
    final Status status;
    final long observedAt;

    private CodexQuickReading(Integer fiveHourPercent, Integer weeklyPercent,
                              Status status, long observedAt) {
        this.fiveHourPercent = fiveHourPercent;
        this.weeklyPercent = weeklyPercent;
        this.status = status;
        this.observedAt = observedAt;
    }

    static CodexQuickReading from(QuotaSnapshot snapshot, long now) {
        if (snapshot.state == QuotaSnapshot.State.DISCONNECTED
                || snapshot.state == QuotaSnapshot.State.RECONNECT_REQUIRED
                || snapshot.state == QuotaSnapshot.State.UNAVAILABLE) {
            return new CodexQuickReading(null, null, Status.DISCONNECTED, 0);
        }
        Integer fiveHour = percent(snapshot, 300);
        Integer weekly = percent(snapshot, 10080);
        if (snapshot.observedAt <= 0 || (fiveHour == null && weekly == null)) {
            return new CodexQuickReading(null, null, Status.NO_READING, 0);
        }
        Status status = snapshot.stale(now) || snapshot.state == QuotaSnapshot.State.FAILED
                ? Status.CACHED : Status.CURRENT;
        return new CodexQuickReading(fiveHour, weekly, status, snapshot.observedAt);
    }

    private static Integer percent(QuotaSnapshot snapshot, int minutes) {
        for (QuotaMetric metric : snapshot.metrics) {
            if (metric.windowMinutes != minutes || metric.unit != QuotaMetric.Unit.PERCENT) {
                continue;
            }
            Integer value = metric.remainingPercent();
            if (value != null) return value;
        }
        return null;
    }
}
