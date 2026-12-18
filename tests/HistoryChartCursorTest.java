package fr.widget.quotas;

import java.util.Arrays;
import java.util.List;

public final class HistoryChartCursorTest {
    private static final long T = 1_000_000L;
    private static final int FIVE = QuotaHistory.FIVE_HOURS;
    private static final int WEEK = QuotaHistory.WEEKLY;
    private static int cases;
    public static void main(String[] args) {
        QuotaHistory.Point a = QuotaHistory.Point.of(T, T + 80_000L, 72);
        QuotaHistory.Point b = QuotaHistory.Point.of(T + 10_000L, T + 80_000L, 60);
        QuotaHistory.Point w = QuotaHistory.Point.of(T + 10_000L, T + 900_000L, 7);
        QuotaHistory.Point c = QuotaHistory.Point.of(T + 600_000L, T + 990_000L, 4);
        List<QuotaHistory.Sample> values = Arrays.asList(sample(a, null), sample(b, w), sample(c, null));
        check(a, HistoryChartCursor.nearby(values, FIVE, T, 0), "exact");
        check(b, HistoryChartCursor.nearby(values, FIVE, T + 6_000L, 6_000L), "nearest");
        check(a, HistoryChartCursor.nearby(values, FIVE, T + 5_000L, 5_000L), "tie earlier");
        check(null, HistoryChartCursor.nearby(values, FIVE, T + 300_000L, 100_000L), "no fake value in a gap");
        check(w, HistoryChartCursor.nearby(values, WEEK, b.observed, 0), "weekly is independent");
        check(null, HistoryChartCursor.nearby(values, WEEK, a.observed, 0), "weekly value missing");
        check(a, HistoryChartCursor.step(values, FIVE, null, true), "first");
        check(c, HistoryChartCursor.step(values, FIVE, null, false), "last");
        check(c, HistoryChartCursor.step(values, FIVE, b, true), "next");
        check(a, HistoryChartCursor.step(values, FIVE, b, false), "previous");
        check(null, HistoryChartCursor.step(values, FIVE, c, true), "end of series");
        check(null, HistoryChartCursor.step(values, WEEK, w, true), "skip missing values");
        System.out.println(cases + " Codex history cursor tests passed");
    }
    private static QuotaHistory.Sample sample(QuotaHistory.Point five, QuotaHistory.Point week) {
        return new QuotaHistory.Sample(five.observed, five, week);
    }
    private static void check(QuotaHistory.Point expected, QuotaHistory.Point actual, String label) {
        if (expected != actual) throw new AssertionError(label);
        cases++;
    }
}
