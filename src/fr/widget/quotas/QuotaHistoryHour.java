package fr.widget.quotas;

import java.util.List;
import java.util.concurrent.TimeUnit;

/** Trailing-hour summary of the newest uninterrupted run of real quota readings. */
final class QuotaHistoryHour {
    private static final long HOUR = TimeUnit.HOURS.toMillis(1);
    final QuotaHistory.Point first;
    final QuotaHistory.Point last;
    final QuotaHistory.Point dropStart;
    final QuotaHistory.Point dropEnd;

    private QuotaHistoryHour(QuotaHistory.Point first, QuotaHistory.Point last,
                             QuotaHistory.Point dropStart, QuotaHistory.Point dropEnd) {
        this.first = first;
        this.last = last;
        this.dropStart = dropStart;
        this.dropEnd = dropEnd;
    }

    int change() {
        return last.remaining - first.remaining;
    }

    int largestDrop() {
        return dropStart == null ? 0 : dropStart.remaining - dropEnd.remaining;
    }

    boolean highlights(QuotaHistory.Point left, QuotaHistory.Point right) {
        return dropStart != null && dropStart == left && dropEnd == right;
    }

    static QuotaHistoryHour calculate(List<QuotaHistory.Sample> samples, int duration, long now) {
        QuotaHistory.Point first = null;
        QuotaHistory.Point previous = null;
        QuotaHistory.Point dropStart = null;
        QuotaHistory.Point dropEnd = null;
        int largest = 0;
        for (QuotaHistory.Sample sample : samples) {
            if (sample.observed < now - HOUR || sample.observed > now) continue;
            QuotaHistory.Point current = sample.point(duration);
            if (!QuotaHistory.connected(previous, current)) {
                // A missing value, a gap or a renewal ends the comparable run.
                first = current;
                dropStart = null;
                dropEnd = null;
                largest = 0;
            } else {
                int drop = previous.remaining - current.remaining;
                if (drop > 0 && drop >= largest) {
                    // When tied, highlight the most recent pair.
                    largest = drop;
                    dropStart = previous;
                    dropEnd = current;
                }
            }
            previous = current;
        }
        return first == null || first == previous ? null
                : new QuotaHistoryHour(first, previous, dropStart, dropEnd);
    }
}
