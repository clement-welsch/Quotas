package fr.widget.quotas;

import java.util.List;

public final class CodexQuickReadingTest {
    private static final long NOW = 1700000000000L;
    private static final QuotaSnapshot.State READY = QuotaSnapshot.State.READY;

    public static void main(String[] args) {
        QuotaMetric five = metric(300, 100, NOW + 1000);
        QuotaMetric week = metric(10080, 31, 0);
        check(read(READY, NOW - 1000, week, five), 0, 69, CodexQuickReading.Status.CURRENT);
        check(read(READY, NOW - 1000, week), null, 69, CodexQuickReading.Status.CURRENT);
        check(read(READY, NOW - 1000, five), 0, null, CodexQuickReading.Status.CURRENT);
        check(read(READY, NOW - 1800000, five), 0, null, CodexQuickReading.Status.CACHED);
        check(read(READY, NOW - 1000, metric(300, 42, NOW)), 58, null,
                CodexQuickReading.Status.CACHED);
        check(read(QuotaSnapshot.State.FAILED, NOW - 1000, week), null, 69,
                CodexQuickReading.Status.CACHED);
        check(read(QuotaSnapshot.State.DISCONNECTED, NOW - 1000, week), null, null,
                CodexQuickReading.Status.DISCONNECTED);
        check(read(QuotaSnapshot.State.RECONNECT_REQUIRED, NOW - 1000, five, week),
                null, null, CodexQuickReading.Status.DISCONNECTED);
        check(read(QuotaSnapshot.State.PENDING, 0, five), null, null,
                CodexQuickReading.Status.NO_READING);
        check(read(READY, NOW - 1000, metric(60, 10, 0), metric(300, Double.NaN, 0)),
                null, null, CodexQuickReading.Status.NO_READING);
        check(read(READY, NOW + 1000, week), null, 69, CodexQuickReading.Status.CACHED);
        System.out.println("11 Codex Quick Settings checks passed");
    }

    private static QuotaMetric metric(int window, double used, long reset) {
        return new QuotaMetric("test", window, used, null, QuotaMetric.Unit.PERCENT,
                QuotaMetric.Direction.USED, reset);
    }

    private static CodexQuickReading read(QuotaSnapshot.State state, long observed,
                                        QuotaMetric... metrics) {
        return CodexQuickReading.from(new QuotaSnapshot(List.of(metrics), state,
                observed, QuotaSnapshot.Compact.IN_ORDER), NOW);
    }

    private static void check(CodexQuickReading read, Integer five, Integer weekly,
                              CodexQuickReading.Status status) {
        if (!java.util.Objects.equals(five, read.fiveHourPercent)
                || !java.util.Objects.equals(weekly, read.weeklyPercent)
                || status != read.status) {
            throw new AssertionError("Unexpected quick reading: " + read.status + ", "
                    + read.fiveHourPercent + ", " + read.weeklyPercent);
        }
    }
}
