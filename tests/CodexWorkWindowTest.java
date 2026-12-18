package fr.widget.quotas;

import java.util.Arrays;

public final class CodexWorkWindowTest {
    private static final long NOW = 2_000_000_000L;
    private static final long H = NOW + 60_000L;
    private static final long W = NOW + 3_600_000L;
    private static final int FIVE = CodexWorkWindow.FIVE_HOUR_BLOCK;
    private static final int WEEK = CodexWorkWindow.WEEKLY_BLOCK;
    private static final QuotaSnapshot.State READY = QuotaSnapshot.State.READY;
    private static int cases;

    public static void main(String[] args) {
        check("5h only", FIVE, H, READY, NOW, window(300, 0, H), window(10080, 7, W));
        check("weekly only", WEEK, W, READY, NOW, window(300, 80, H), window(10080, 0, W));
        check("both wait until later", FIVE | WEEK, W, READY, NOW, window(300, 0, H), window(10080, 0, W));
        check("not hardcoded to weekly", FIVE | WEEK, W, READY, NOW, window(10080, 0, H), window(300, 0, W));
        check("same deadline", FIVE | WEEK, H, READY, NOW, window(300, 0, H), window(10080, 0, H));
        check("low is not exhausted", 0, 0, READY, NOW, window(300, 0.1, H), window(10080, 7, W));
        check("unknown data are not exhausted", 0, 0, READY, NOW, window(300, Double.NaN, H));
        check("missing unrelated window does not invent a block", FIVE, H, READY, NOW, window(300, 0, H));
        check("one missing deadline makes latest unknown", FIVE | WEEK, 0, READY, NOW,
                window(300, 0, 0), window(10080, 0, W));
        check("deadline passed", WEEK, 0, READY, NOW, window(10080, 0, NOW - 1));
        check("at deadline", FIVE, 0, READY, NOW, window(300, 0, NOW));
        check("stale at 30 min", 0, 0, READY, NOW - 1_800_000L, window(300, 0, H));
        check("fresh just before stale", FIVE, H, READY, NOW - 1_799_999L, window(300, 0, H));
        check("future read", 0, 0, READY, NOW + 1, window(300, 0, H));
        check("unsupported duration", 0, 0, READY, NOW, window(1440, 0, H));
        check("non-percent reading", 0, 0, READY, NOW, new QuotaMetric(
                "credits", 300, 0, 100.0, QuotaMetric.Unit.CREDITS, QuotaMetric.Direction.REMAINING, H));
        for (QuotaSnapshot.State state : QuotaSnapshot.State.values()) {
            if (state != READY) check("suppressed " + state, 0, 0, state, NOW, window(300, 0, H));
        }
        check("after renewal", 0, 0, READY, NOW, window(300, 100, W), window(10080, 25, W));
        System.out.println(cases + " Codex work window tests passed");
    }

    private static QuotaMetric window(int mins, double left, long end) {
        return new QuotaMetric("codex", mins, 100 - left, null,
                QuotaMetric.Unit.PERCENT, QuotaMetric.Direction.USED, end);
    }

    private static void check(String label, int blocked, long recheckAt, QuotaSnapshot.State state,
                              long observed, QuotaMetric... metrics) {
        QuotaSnapshot snapshot = new QuotaSnapshot(Arrays.asList(metrics), state, observed, QuotaSnapshot.Compact.IN_ORDER);
        CodexWorkWindow result = CodexWorkWindow.read(snapshot, NOW);
        if (blocked == 0 ? result != null : result == null || result.blocked != blocked || result.recheckAt != recheckAt) {
            throw new AssertionError(label);
        }
        cases++;
    }
}
