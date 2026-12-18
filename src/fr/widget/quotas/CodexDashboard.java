package fr.widget.quotas;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Display rules for the Codex dashboard; never predicts a reset or substitutes history for a reading. */
final class CodexDashboard {
    private CodexDashboard() {}

    static final class Reading {
        final HistoryCurrentReading reading;
        final long resetAt;

        Reading(HistoryCurrentReading reading, long resetAt) {
            this.reading = reading;
            this.resetAt = resetAt;
        }
    }

    static Reading window(QuotaSnapshot snapshot, int duration, long now) {
        HistoryCurrentReading reading = HistoryCurrentReading.forWindow(snapshot, duration, now);
        if (reading.remaining != null) {
            for (QuotaMetric metric : snapshot.metrics) {
                if (metric.windowMinutes == duration && metric.unit == QuotaMetric.Unit.PERCENT
                        && metric.remainingPercent() != null) {
                    return new Reading(reading, metric.resetMillis);
                }
            }
        }
        return new Reading(reading, 0);
    }

    static int nextWindow(Reading five, Reading week, long now) {
        // If a known deadline has already passed, refresh before claiming which comes next.
        if (expired(five, now) || expired(week, now)) return 0;
        if (five.resetAt > now && (week.resetAt == 0 || five.resetAt <= week.resetAt)) {
            return QuotaHistory.FIVE_HOURS;
        }
        return week.resetAt > now ? QuotaHistory.WEEKLY : 0;
    }

    /** Match the regular widget: color any known balance, and identify cache separately. */
    static QuotaTone gaugeTone(Reading window) {
        return QuotaTone.forRemaining(window.reading.remaining);
    }

    static boolean expired(Reading window, long now) {
        return window.resetAt > 0 && window.resetAt <= now;
    }

    static long minutesUntil(long deadline, long now) {
        return deadline <= now ? 0 : (deadline - now - 1) / TimeUnit.MINUTES.toMillis(1) + 1;
    }

    static boolean landscape(boolean rotated, int widthDp, float scale) {
        return rotated && widthDp >= 600 && scale <= 1.15f;
    }

    static boolean circular(boolean landscape, int widthDp, float scale) {
        return scale <= 1.15f && widthDp >= (landscape ? 720 : 360);
    }

    /** Radius containing the corners of either centered label, including the stacked 100%. */
    static float gaugeLabelRadius(float inlineWidth, float inlineHeight, float digitsWidth,
            float digitsHeight, float percentWidth, float percentHeight, float gap) {
        double inline = Math.hypot(inlineWidth / 2f, inlineHeight / 2f);
        double stacked = Math.hypot(Math.max(digitsWidth, percentWidth) / 2f,
                (digitsHeight + gap + percentHeight) / 2f);
        return (float) Math.max(inline, stacked);
    }

    /** Segments are observed points only. A changed window or missed reading breaks the line. */
    static List<List<QuotaHistory.Point>> series(List<QuotaHistory.Sample> samples, int window) {
        List<List<QuotaHistory.Point>> segments = new ArrayList<>();
        List<QuotaHistory.Point> current = Collections.emptyList();
        QuotaHistory.Point previous = null;
        for (QuotaHistory.Sample sample : samples) {
            QuotaHistory.Point point = sample.point(window);
            if (point != null) {
                if (!QuotaHistory.connected(previous, point)) {
                    current = new ArrayList<>();
                    segments.add(current);
                }
                current.add(point);
            }
            previous = point;
        }
        return segments;
    }
}
