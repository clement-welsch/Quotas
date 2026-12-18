package fr.widget.quotas;

import java.util.Arrays;
import java.util.List;

public final class CodexDashboardTest {
    private static final long NOW = 2_000_000_000L;
    private static final long MINUTE = 60_000L;
    private static final int FIVE = QuotaHistory.FIVE_HOURS;
    private static final int WEEK = QuotaHistory.WEEKLY;
    private static int cases;

    public static void main(String[] args) {
        QuotaMetric five = row(FIVE, 0, NOW + MINUTE);
        QuotaMetric week = row(WEEK, 34, NOW + 100 * MINUTE);
        QuotaSnapshot both = snapshot(QuotaSnapshot.State.READY, NOW, week, five);
        CodexDashboard.Reading a = window(both, FIVE), b = window(both, WEEK);
        check("duration rather than order", a.reading.remaining == 0 && b.reading.remaining == 34);
        check("published deadline", a.resetAt == NOW + MINUTE);
        check("next is 5h", CodexDashboard.nextWindow(a, b, NOW) == FIVE);
        check("expired does not invent a reset", CodexDashboard.nextWindow(a, b, a.resetAt) == 0);
        check("expired reading is still real but cached",
                window(snapshot(QuotaSnapshot.State.READY, NOW, row(FIVE, 0, NOW)), FIVE).reading.cached);
        CodexDashboard.Reading missing = window(snapshot(QuotaSnapshot.State.READY, NOW, week), FIVE);
        check("missing 5h is not zero", missing.reading.remaining == null && missing.resetAt == 0);
        check("weekly can be the sole known deadline", CodexDashboard.nextWindow(missing, b, NOW) == WEEK);
        check("do not use account data after logout",
                window(snapshot(QuotaSnapshot.State.DISCONNECTED, NOW, five), FIVE).reading.remaining == null);
        check("do not use a future reading",
                window(snapshot(QuotaSnapshot.State.READY, NOW + 1, five), FIVE).resetAt == 0);
        check("failed refresh retains last reading as cache",
                window(snapshot(QuotaSnapshot.State.FAILED, NOW, week), WEEK).reading.cached);
        check("unknown deadline keeps percent",
                window(snapshot(QuotaSnapshot.State.READY, NOW, row(WEEK, 9, 0)), WEEK).reading.remaining == 9);
        check("invalid duplicate cannot give valid row wrong deadline",
                window(snapshot(QuotaSnapshot.State.READY, NOW, row(FIVE, Double.NaN, 0), five), FIVE).resetAt == a.resetAt);
        check("fresh dashboard gauge follows the balance", CodexDashboard.gaugeTone(a) == QuotaTone.DEPLETED);
        CodexDashboard.Reading cachedWeek = window(snapshot(QuotaSnapshot.State.FAILED, NOW, week), WEEK);
        check("cached dashboard gauge matches widget without claiming freshness",
                cachedWeek.reading.cached && CodexDashboard.gaugeTone(cachedWeek) == QuotaTone.ATTENTION);
        check("missing dashboard gauge stays muted", CodexDashboard.gaugeTone(missing) == QuotaTone.MUTED);
        check("countdown rounds up", CodexDashboard.minutesUntil(NOW + MINUTE + 1, NOW) == 2);
        check("countdown never negative", CodexDashboard.minutesUntil(NOW - 1, NOW) == 0);
        float sharedRadius = CodexDashboard.gaugeLabelRadius(48, 16, 40, 16, 10, 10, 1);
        check("shared numerals fit one-line 99% and stacked 100%",
                sharedRadius >= (float) Math.hypot(24, 8)
                && sharedRadius >= (float) Math.hypot(20, 13.5));
        float tallStack = CodexDashboard.gaugeLabelRadius(24, 15, 20, 22, 14, 14, 2);
        check("tight ring uses the stacked corner to constrain every reading",
                tallStack == (float) Math.hypot(10, 19));
        check("portrait uses two rings on normal width", CodexDashboard.circular(false, 384, 1));
        check("small width uses bars", !CodexDashboard.circular(false, 320, 1));
        check("landscape supports wider chart", CodexDashboard.landscape(true, 760, 1)
                && CodexDashboard.circular(true, 760, 1));
        check("narrow split screen uses vertical layout", !CodexDashboard.landscape(true, 550, 1));
        check("large text does not force rings or landscape columns",
                !CodexDashboard.landscape(true, 800, 1.4f) && !CodexDashboard.circular(false, 800, 1.4f));

        long reset = NOW + MINUTE;
        QuotaHistory.Point p1 = QuotaHistory.Point.of(NOW - 80 * MINUTE, reset, 72);
        QuotaHistory.Point p2 = QuotaHistory.Point.of(NOW - 70 * MINUTE, reset, 64);
        QuotaHistory.Point p3 = QuotaHistory.Point.of(NOW - 60 * MINUTE, reset, 60);
        QuotaHistory.Point p4 = QuotaHistory.Point.of(NOW - 20 * MINUTE, reset, 0);
        QuotaHistory.Point p5 = QuotaHistory.Point.of(NOW - 10 * MINUTE, reset + MINUTE, 90);
        List<QuotaHistory.Sample> samples = Arrays.asList(sample(p1), sample(p2),
                new QuotaHistory.Sample(NOW - 65 * MINUTE, null, null), sample(p3), sample(p4), sample(p5));
        List<List<QuotaHistory.Point>> series = CodexDashboard.series(samples, FIVE);
        check("only adjacent same-window observations are connected",
                series.size() == 4 && series.get(0).equals(Arrays.asList(p1, p2)));
        check("missed observation and renewals make gaps",
                series.get(1).get(0) == p3 && series.get(2).get(0) == p4 && series.get(3).get(0) == p5);
        check("weekly does not reuse 5h observations", CodexDashboard.series(samples, WEEK).isEmpty());
        System.out.println("CodexDashboardTest: " + cases + " cases");
    }

    private static QuotaHistory.Sample sample(QuotaHistory.Point p) { return new QuotaHistory.Sample(p.observed, p, null); }
    private static CodexDashboard.Reading window(QuotaSnapshot snapshot, int duration) {
        return CodexDashboard.window(snapshot, duration, NOW);
    }
    private static QuotaMetric row(int duration, double remaining, long reset) {
        return new QuotaMetric("fixture", duration, remaining, null, QuotaMetric.Unit.PERCENT,
                QuotaMetric.Direction.REMAINING, reset);
    }
    private static QuotaSnapshot snapshot(QuotaSnapshot.State state, long observed, QuotaMetric... metrics) {
        return new QuotaSnapshot(Arrays.asList(metrics), state, observed, QuotaSnapshot.Compact.IN_ORDER);
    }
    private static void check(String label, boolean condition) {
        if (!condition) throw new AssertionError(label);
        cases++;
    }
}
