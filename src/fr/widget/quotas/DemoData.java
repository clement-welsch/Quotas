package fr.widget.quotas;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Synthetic readings only. No Android context, storage or network dependencies. */
final class DemoData {
    static final int FIVE_REMAINING = 32;
    static final int WEEK_REMAINING = 68;
    private static final long MINUTE = 60000L;
    private DemoData() {}

    static QuotaSnapshot snapshot(long now) {
        return new QuotaSnapshot(Arrays.asList(
                new QuotaMetric("five_hours", QuotaHistory.FIVE_HOURS, FIVE_REMAINING, null, QuotaMetric.Unit.PERCENT,
                        QuotaMetric.Direction.REMAINING, now + 90 * MINUTE),
                new QuotaMetric("weekly", QuotaHistory.WEEKLY, WEEK_REMAINING, null, QuotaMetric.Unit.PERCENT,
                        QuotaMetric.Direction.REMAINING, now + 2880 * MINUTE)),
                QuotaSnapshot.State.READY, now, QuotaSnapshot.Compact.IN_ORDER);
    }

    static List<QuotaHistory.Sample> history(long now, long range) {
        List<QuotaHistory.Sample> samples = new ArrayList<>();
        long step = 15 * MINUTE;
        long fiveReset = now + 90 * MINUTE;
        long weekReset = now + 2880 * MINUTE;
        for (long offset = Math.min(range, QuotaHistory.WEEK_RANGE) / step; offset >= 0; offset--) {
            long at = now - offset * step;
            long fiveCycles = (fiveReset - at - 1) / (300 * MINUTE);
            long weekCycles = (weekReset - at - 1) / (10080 * MINUTE);
            long f = fiveReset - fiveCycles * 300 * MINUTE;
            long w = weekReset - weekCycles * 10080 * MINUTE;
            int five = fiveCycles == 0 ? Math.min(100, FIVE_REMAINING + (int) offset * 4)
                    : (int) ((f - at) * 100 / (300 * MINUTE));
            int week = weekCycles == 0 ? Math.min(100, WEEK_REMAINING + (int) (offset / 12))
                    : (int) ((w - at) * 100 / (10080 * MINUTE));
            samples.add(new QuotaHistory.Sample(at, QuotaHistory.Point.of(at, f, five),
                    QuotaHistory.Point.of(at, w, week)));
        }
        return samples;
    }
}
