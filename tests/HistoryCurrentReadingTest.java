package fr.widget.quotas;

import java.util.Arrays;

public final class HistoryCurrentReadingTest {
    private static final long NOW = 2_000_000_000L;
    private static final long END = NOW + 60_000L;
    private static final int FIVE = 300;
    private static final int WEEK = 10080;
    private static final QuotaSnapshot.State READY = QuotaSnapshot.State.READY;
    private static int cases;

    public static void main(String[] args) {
        QuotaMetric five = row(FIVE, 75, END);
        QuotaMetric week = row(WEEK, 7, END);
        check("5h", FIVE, 75, false, NOW, READY, NOW, week, five);
        check("weekly", WEEK, 7, false, NOW, READY, NOW, week, five);
        check("switch back", FIVE, 75, false, NOW, READY, NOW, week, five);
        check("missing 5h does not use week", FIVE, null, false, NOW, READY, NOW, week);
        check("unknown is not zero", WEEK, null, false, NOW, READY, NOW, row(WEEK, Double.NaN, END));
        check("zero is a real number", FIVE, 0, false, NOW, READY, NOW, row(FIVE, 0, END));
        check("missing reset keeps the known reading", WEEK, 7, false, NOW, READY, NOW, row(WEEK, 7, 0));
        check("expired 5h is cached", FIVE, 75, true, NOW, READY, NOW, row(FIVE, 75, NOW), week);
        check("expired 5h does not make week stale", WEEK, 7, false, NOW, READY, NOW, row(FIVE, 75, NOW), week);
        check("failed refresh", FIVE, 75, true, NOW, QuotaSnapshot.State.FAILED, NOW, five);
        check("stale", WEEK, 7, true, NOW-1_800_000L, READY, NOW-1_800_000L, week);
        check("disconnect hides saved quota", WEEK, null, false, 0, QuotaSnapshot.State.DISCONNECTED, NOW, week);
        check("never observed", FIVE, null, false, 0, QuotaSnapshot.State.PENDING, 0, five);
        check("future timestamp", FIVE, null, false, 0, READY, NOW+1, five);
        check("non percent not a quota", FIVE, null, false, NOW, READY, NOW, new QuotaMetric(
                "credit", FIVE, 7, 100.0, QuotaMetric.Unit.CREDITS, QuotaMetric.Direction.REMAINING, END));
        if (QuotaTone.forRemaining(-1) != QuotaTone.MUTED || QuotaTone.forRemaining(101) != QuotaTone.MUTED)
            throw new AssertionError("Invalid percentages must not signal depletion or availability");
        cases++;
        color(0, false, QuotaTone.DEPLETED);
        color(1, false, QuotaTone.CRITICAL);
        color(7, false, QuotaTone.CRITICAL);
        color(19, false, QuotaTone.CRITICAL);
        color(20, false, QuotaTone.ATTENTION);
        color(49, false, QuotaTone.ATTENTION);
        color(50, false, QuotaTone.NORMAL);
        color(100, false, QuotaTone.NORMAL);
        color(0, true, QuotaTone.MUTED);
        color(null, false, QuotaTone.MUTED);
        System.out.println(cases + " Codex history current reading tests passed");
    }

    private static void color(Integer percent, boolean cached, QuotaTone expected) {
        QuotaMetric value = row(FIVE, percent == null ? Double.NaN : percent, END);
        QuotaSnapshot snapshot = new QuotaSnapshot(Arrays.asList(value),
                cached ? QuotaSnapshot.State.FAILED : READY, NOW, QuotaSnapshot.Compact.IN_ORDER);
        if (HistoryCurrentReading.forWindow(snapshot, FIVE, NOW).tone() != expected) {
            throw new AssertionError("Wrong tone for " + percent + ", cached=" + cached);
        }
        cases++;
    }

    private static QuotaMetric row(int window, double remaining, long reset) {
        return new QuotaMetric("codex", window, remaining, null, QuotaMetric.Unit.PERCENT,
                QuotaMetric.Direction.REMAINING, reset);
    }

    private static void check(String label, int window, Integer expected, boolean cached, long observedOut,
                              QuotaSnapshot.State state, long observedIn, QuotaMetric... metrics) {
        QuotaSnapshot snapshot = new QuotaSnapshot(Arrays.asList(metrics), state, observedIn, QuotaSnapshot.Compact.IN_ORDER);
        HistoryCurrentReading reading = HistoryCurrentReading.forWindow(snapshot, window, NOW);
        if (!java.util.Objects.equals(expected, reading.remaining) || reading.cached != cached
                || reading.observedAt != observedOut) throw new AssertionError(label);
        cases++;
    }
}
