package fr.widget.quotas;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

final class QuotaSnapshot {
    enum State { UNAVAILABLE, DISCONNECTED, RECONNECT_REQUIRED, PENDING, REFRESHING, FAILED, READY }
    enum Compact { IN_ORDER, TIGHTEST_FIRST }
    enum FailureReason {
        UNKNOWN, OFFLINE, TIMED_OUT;

        static FailureReason persisted(String value) {
            if ("OFFLINE".equals(value)) return OFFLINE;
            if ("TIMED_OUT".equals(value)) return TIMED_OUT;
            return UNKNOWN;
        }

        static FailureReason fromException(Exception error) {
            return error instanceof java.net.SocketTimeoutException ? TIMED_OUT : UNKNOWN;
        }
    }

    final List<QuotaMetric> metrics;
    final State state;
    final long observedAt;
    final Compact compact;
    final FailureReason failureReason;

    QuotaSnapshot(List<QuotaMetric> metrics, State state, long observedAt, Compact compact) {
        this(metrics, state, observedAt, compact, FailureReason.UNKNOWN);
    }

    QuotaSnapshot(List<QuotaMetric> metrics, State state, long observedAt, Compact compact,
                  FailureReason failureReason) {
        this.failureReason = state == State.FAILED ? failureReason : FailureReason.UNKNOWN;
        this.metrics = Collections.unmodifiableList(new ArrayList<>(metrics));
        this.state = state;
        this.observedAt = observedAt;
        this.compact = compact;
    }

    List<QuotaMetric> rows(boolean isCompact) {
        if (isCompact && compact == Compact.TIGHTEST_FIRST) {
            return metrics.stream().min(Comparator.comparingInt(metric -> {
                Integer value = metric.remainingPercent();
                return value == null ? Integer.MAX_VALUE : value;
            })).map(Collections::singletonList).orElseGet(Collections::emptyList);
        }
        return metrics.subList(0, Math.min(isCompact ? 2 : 3, metrics.size()));
    }

    boolean stale(long now) {
        return QuotaTiming.stale(observedAt, now) || metrics.stream()
                .anyMatch(metric -> metric.hasResetTime() && metric.resetMillis <= now);
    }
}
