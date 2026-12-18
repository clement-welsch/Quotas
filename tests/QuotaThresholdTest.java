package fr.widget.quotas;

public final class QuotaThresholdTest {
    private static final long MINUTE = 60_000L;
    private static final long NOW = 2_000_000_000L;
    private static final long END = NOW + 2 * MINUTE;
    private static int cases;

    public static void main(String[] args) {
        check(true, window(300, 19, END), NOW, NOW, 0, "first low 5 h sample");
        check(true, window(10080, 19.9, END), NOW, NOW, 0, "first low weekly sample");
        check(false, window(300, 20, END), NOW, NOW, 0, "strictly below 20 percent");
        check(false, window(300, 72, END), NOW, NOW, 0, "ample remaining quota");
        check(true, window(300, 0, END), NOW, NOW, 0, "depleted but active");
        check(false, window(300, Double.NaN, END), NOW, NOW, 0, "unknown remaining");
        check(false, window(300, 19, 0), NOW, NOW, 0, "unknown reset");
        check(false, window(300, 19, NOW), NOW, NOW, 0, "reset reached");
        check(false, window(300, 19, NOW - 1), NOW, NOW, 0, "reset overdue");
        check(false, window(300, 19, END), NOW - 30 * MINUTE, NOW, 0, "stale sample");
        check(false, window(300, 19, END), NOW + 1, NOW, 0, "future timestamp");
        check(false, window(300, 19, END), 0, NOW, 0, "missing timestamp");
        check(false, window(300, 1, END), NOW, NOW, END, "repeat while low");
        check(false, window(300, 1, END + MINUTE), NOW, NOW, END, "changed reset while previous alerted window still active");
        check(false, window(300, 1, END - MINUTE), NOW, NOW, END, "older reset");
        check(true, window(10080, 1, END), NOW, NOW, 0, "weekly uses separate marker");
        check(true, window(300, 1, END + 300 * MINUTE), END, END, END, "first low reading after reset");
        check(false, window(1440, 19, END), NOW, NOW, 0, "unsupported duration");
        check(false, new QuotaMetric("credits", 300, 10, 100.0,
                    QuotaMetric.Unit.CREDITS, QuotaMetric.Direction.REMAINING, END),
                NOW, NOW, 0, "non-OpenAI-style percent window");
        custom(true, window(10080, 7, END), NOW, NOW, 0, 20, "7 percent weekly");
        custom(true, window(10080, 25, END), NOW, NOW, 0, 35, "shared threshold adjusted");
        custom(false, window(10080, 35, END), NOW, NOW, 0, 35, "exact adjusted boundary");
        custom(false, window(10080, 7, END), NOW, NOW, END, 35, "adjusting does not duplicate notification");
        custom(false, window(300, 6, END), NOW, NOW, 0, 5, "lower adjusted threshold");
        custom(false, window(300, 0, END), NOW, NOW, 0, 100, "invalid threshold");
        System.out.println(cases + " Codex threshold tests passed");
    }

    private static QuotaMetric window(int minutes, double remaining, long reset) {
        return new QuotaMetric("codex", minutes, 100 - remaining, null, QuotaMetric.Unit.PERCENT,
                QuotaMetric.Direction.USED, reset);
    }

    private static void check(boolean expected, QuotaMetric metric, long observedAt, long now,
                              long lastAlertedReset, String label) {
        custom(expected, metric, observedAt, now, lastAlertedReset, 20, label);
    }

    private static void custom(boolean expected, QuotaMetric metric, long observedAt, long now,
                               long lastAlertedReset, int threshold, String label) {
        if (expected != QuotaThreshold.shouldNotify(metric, observedAt, now, lastAlertedReset, threshold)) {
            throw new AssertionError(label);
        }
        cases++;
    }
}
