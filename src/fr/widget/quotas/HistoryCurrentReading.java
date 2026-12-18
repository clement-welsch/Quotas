package fr.widget.quotas;

/** Pulls only the active window from the latest account reading, never from a graph point. */
final class HistoryCurrentReading {
    final Integer remaining;
    final long observedAt;
    final boolean cached;

    private HistoryCurrentReading(Integer remaining, long observedAt, boolean cached) {
        this.remaining = remaining;
        this.observedAt = observedAt;
        this.cached = cached;
    }

    QuotaTone tone() {
        return cached ? QuotaTone.MUTED : QuotaTone.forRemaining(remaining);
    }

    static HistoryCurrentReading forWindow(QuotaSnapshot snapshot, int minutes, long now) {
        if (snapshot.state == QuotaSnapshot.State.DISCONNECTED || snapshot.state == QuotaSnapshot.State.UNAVAILABLE
                || snapshot.observedAt <= 0 || snapshot.observedAt > now) {
            return new HistoryCurrentReading(null, 0, false);
        }
        for (QuotaMetric metric : snapshot.metrics) {
            if (metric.windowMinutes != minutes || metric.unit != QuotaMetric.Unit.PERCENT) continue;
            Integer remaining = metric.remainingPercent();
            if (remaining == null) continue;
            boolean expired = metric.hasResetTime() && metric.resetMillis <= now;
            boolean cached = snapshot.state == QuotaSnapshot.State.FAILED || expired
                    || QuotaTiming.stale(snapshot.observedAt, now);
            return new HistoryCurrentReading(remaining, snapshot.observedAt, cached);
        }
        return new HistoryCurrentReading(null, snapshot.observedAt, false);
    }
}
