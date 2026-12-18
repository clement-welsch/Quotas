package fr.widget.quotas;

import java.util.List;

/** Display-only time domain. Never modifies persisted samples or the CSV range. */
final class HistoryViewport {
    private static final long MINUTE = 60_000L;
    static final long MIN_SPAN = MINUTE;

    final long start;
    final long end;

    HistoryViewport(long start, long end) {
        this.start = start;
        this.end = end;
    }

    /** Fit the latest hour of readings, relative to the latest observation, not the wall clock. */
    static HistoryViewport recent(List<QuotaHistory.Sample> samples, int window) {
        long last = 0;
        for (int i = samples.size() - 1; i >= 0; i--) {
            QuotaHistory.Point point = samples.get(i).point(window);
            if (point != null) {
                last = point.observed;
                break;
            }
        }
        if (last == 0) return null;
        long first = last;
        for (QuotaHistory.Sample sample : samples) {
            QuotaHistory.Point point = sample.point(window);
            if (point != null && point.observed >= last - 60 * MINUTE) {
                first = point.observed;
                break;
            }
        }
        long padding = Math.max(MINUTE, (last - first) / 8);
        return new HistoryViewport(first - padding, last + padding);
    }

    long span() {
        return end - start;
    }

    boolean contains(long time) {
        return start <= time && time <= end;
    }

    long at(double fraction) {
        return start + Math.round(span() * unit(fraction));
    }

    HistoryViewport clamp(long beginning, long width) {
        long length = Math.min(span(), Math.max(MIN_SPAN, width));
        long left = Math.max(start, Math.min(end - length, beginning));
        return new HistoryViewport(left, left + length);
    }

    HistoryViewport panWithin(HistoryViewport domain, double fraction) {
        if (!Double.isFinite(fraction)) return this;
        double step = Math.max(-1, Math.min(1, fraction));
        return domain.clamp(start + Math.round(span() * step), span());
    }

    HistoryViewport scaleWithin(HistoryViewport domain, double factor, double focus) {
        if (!Double.isFinite(factor) || factor <= 0 || !Double.isFinite(focus)) return this;
        double anchor = unit(focus);
        long width = Math.min(domain.span(), Math.max(MIN_SPAN, Math.round(span() / factor)));
        return domain.clamp(at(anchor) - Math.round(width * anchor), width);
    }

    long tickInterval() {
        long spacing = span() / 6;
        for (int minutes : new int[]{1, 2, 5, 10, 15, 30, 60, 120, 240}) {
            if (minutes * MINUTE >= spacing) return minutes * MINUTE;
        }
        return 240 * MINUTE;
    }

    private static double unit(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
