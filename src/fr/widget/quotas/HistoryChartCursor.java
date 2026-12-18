package fr.widget.quotas;

import java.util.List;

final class HistoryChartCursor {
    private HistoryChartCursor() {}

    static QuotaHistory.Point nearby(List<QuotaHistory.Sample> samples, int window, long target, long limit) {
        QuotaHistory.Point best = null;
        long distance = limit;
        for (QuotaHistory.Sample sample : samples) {
            QuotaHistory.Point point = sample.point(window);
            if (point == null) continue;
            long delta = Math.abs(point.observed - target);
            if (delta <= distance && (best == null || delta < distance || point.observed < best.observed)) {
                best = point;
                distance = delta;
            }
        }
        return best;
    }

    static QuotaHistory.Point step(List<QuotaHistory.Sample> samples, int window,
                                   QuotaHistory.Point current, boolean forward) {
        QuotaHistory.Point best = null;
        for (QuotaHistory.Sample sample : samples) {
            QuotaHistory.Point point = sample.point(window);
            if (point == null || (current != null && (forward
                    ? point.observed <= current.observed : point.observed >= current.observed))) continue;
            if (best == null || (forward ? point.observed < best.observed : point.observed > best.observed)) best = point;
        }
        return best;
    }
}
