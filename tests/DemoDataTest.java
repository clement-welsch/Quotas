package fr.widget.quotas;

import java.util.List;

public final class DemoDataTest {
    private static void require(boolean actual, String message) {
        if (!actual) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        long now = 1_800_000_000_000L;
        QuotaSnapshot snapshot = DemoData.snapshot(now);
        require(snapshot.observedAt == now && snapshot.metrics.size() == 2, "snapshot");
        for (long range : new long[]{QuotaHistory.RANGE, QuotaHistory.WEEK_RANGE}) {
            List<QuotaHistory.Sample> history = DemoData.history(now, range);
            require(history.size() == range / 900_000L + 1, "period coverage");
            require(history.get(0).observed == now - range, "period starts at the boundary");
            long previous = now - range - 1;
            for (QuotaHistory.Sample sample : history) {
                require(sample.observed > previous, "ordered timestamps");
                for (QuotaHistory.Point point : new QuotaHistory.Point[]{sample.five, sample.week}) {
                    require(point != null && point.reset > point.observed, "future window reset");
                    require(point.remaining >= 0 && point.remaining <= 100, "percent bounds");
                }
                previous = sample.observed;
            }
            QuotaHistory.Sample latest = history.get(history.size() - 1);
            require(latest.observed == now, "latest timestamp");
            require(latest.five.remaining == snapshot.metrics.get(0).amount, "matching five-hour reading");
            require(latest.five.reset == snapshot.metrics.get(0).resetMillis, "matching five-hour reset");
            require(latest.week.remaining == snapshot.metrics.get(1).amount, "matching weekly reading");
            require(latest.week.reset == snapshot.metrics.get(1).resetMillis, "matching weekly reset");
        }
        require(DemoData.history(now, Long.MAX_VALUE).size() == 673, "bounded demo input");
        System.out.println("DemoDataTest passed");
    }
}
