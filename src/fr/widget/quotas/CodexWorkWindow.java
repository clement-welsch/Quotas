package fr.widget.quotas;

/** Earliest time worth rechecking the currently exhausted Codex windows, not a guarantee of availability. */
final class CodexWorkWindow {
    private static final int FIVE_HOURS = 5 * 60;
    private static final int WEEK = 7 * 24 * 60;
    static final int FIVE_HOUR_BLOCK = 1;
    static final int WEEKLY_BLOCK = 2;

    final int blocked;
    final long recheckAt;

    private CodexWorkWindow(int blocked, long recheckAt) {
        this.blocked = blocked;
        this.recheckAt = recheckAt;
    }

    static CodexWorkWindow read(QuotaSnapshot snapshot, long now) {
        if (snapshot.state != QuotaSnapshot.State.READY || QuotaTiming.stale(snapshot.observedAt, now)) return null;
        int blocked = 0;
        long lastReset = 0;
        boolean unknownReset = false;
        for (QuotaMetric metric : snapshot.metrics) {
            int flag = metric.windowMinutes == FIVE_HOURS ? FIVE_HOUR_BLOCK
                    : metric.windowMinutes == WEEK ? WEEKLY_BLOCK : 0;
            if (flag == 0 || metric.unit != QuotaMetric.Unit.PERCENT
                    || !Integer.valueOf(0).equals(metric.remainingPercent())) continue;
            blocked |= flag;
            if (metric.resetMillis <= now || metric.resetMillis <= snapshot.observedAt) unknownReset = true;
            else lastReset = Math.max(lastReset, metric.resetMillis);
        }
        return blocked == 0 ? null : new CodexWorkWindow(blocked, unknownReset ? 0 : lastReset);
    }
}
