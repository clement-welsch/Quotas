package fr.widget.quotas;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;

/** Successful Codex readings, keyed by duration instead of primary/secondary slot. */
final class QuotaHistory {
    static final int FIVE_HOURS = 300;
    static final int WEEKLY = 10080;
    static final long RANGE = TimeUnit.HOURS.toMillis(24);
    static final long WEEK_RANGE = TimeUnit.DAYS.toMillis(7);
    // The usual refresh interval is 15 minutes; do not interpolate across missed readings.
    static final long MAX_GAP = TimeUnit.MINUTES.toMillis(30);
    // About 672 at the normal cadence; leave space for manual refreshes.
    static final int MAX_SAMPLES = 4096;

    private QuotaHistory() {}

    static final class Point {
        final long observed;
        final long reset;
        final int remaining;

        private Point(long observed, long reset, int remaining) {
            this.observed = observed;
            this.reset = reset;
            this.remaining = remaining;
        }

        static Point of(long observed, long reset, int remaining) {
            return observed > 0 && reset > observed && remaining >= 0 && remaining <= 100
                    ? new Point(observed, reset, remaining) : null;
        }
    }

    static final class Sample {
        final long observed;
        final Point five;
        final Point week;

        Sample(long observed, Point five, Point week) {
            this.observed = observed;
            this.five = five;
            this.week = week;
        }

        Point point(int duration) {
            if (duration == FIVE_HOURS) return five;
            if (duration == WEEKLY) return week;
            return null;
        }
    }

    static Sample capture(List<QuotaMetric> windows, long observed) {
        Point five = null;
        Point week = null;
        for (QuotaMetric window : windows) {
            if (window.unit != QuotaMetric.Unit.PERCENT) continue;
            Integer remaining = window.remainingPercent();
            if (remaining == null) continue;
            Point point = Point.of(observed, window.resetMillis, remaining);
            if (point == null) continue;
            if (window.windowMinutes == FIVE_HOURS && five == null) five = point;
            if (window.windowMinutes == WEEKLY && week == null) week = point;
        }
        // A missing value is intentionally retained as a break in that series.
        return new Sample(observed, five, week);
    }

    static List<Sample> recent(List<Sample> previous, long now, long range) {
        List<Sample> result = new ArrayList<>();
        long last = 0;
        for (Sample sample : previous) {
            if (sample.observed < now - range || sample.observed > now || sample.observed <= last) continue;
            result.add(sample);
            last = sample.observed;
        }
        return bounded(result);
    }

    static List<Sample> append(List<Sample> previous, Sample sample) {
        List<Sample> result = recent(previous, sample.observed, WEEK_RANGE);
        if (!result.isEmpty() && result.get(result.size() - 1).observed == sample.observed) {
            result.remove(result.size() - 1);
        }
        if (sample.observed > 0) result.add(sample);
        return bounded(result);
    }

    static List<Long> localMidnights(long now, TimeZone zone) {
        List<Long> ticks = new ArrayList<>();
        Calendar calendar = Calendar.getInstance(zone);
        calendar.setTimeInMillis(now);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        // Calendar days, not fixed 24 h jumps: the labels follow the phone's clock on DST changes.
        while (calendar.getTimeInMillis() >= now - WEEK_RANGE) {
            ticks.add(calendar.getTimeInMillis());
            calendar.add(Calendar.DAY_OF_MONTH, -1);
        }
        return ticks;
    }

    private static List<Sample> bounded(List<Sample> result) {
        return result.size() <= MAX_SAMPLES ? result
                : new ArrayList<>(result.subList(result.size() - MAX_SAMPLES, result.size()));
    }

    static boolean connected(Point left, Point right) {
        return left != null && right != null && left.reset == right.reset
                && right.observed > left.observed && right.observed - left.observed < MAX_GAP;
    }

    static boolean repeatedZero(Point lastReading, Point nextReading) {
        return lastReading != null && nextReading != null
                && lastReading.remaining == 0 && nextReading.remaining == 0
                && lastReading.reset == nextReading.reset && nextReading.observed > lastReading.observed;
    }

    /** Graph boundary only: never a stored reading or cursor target. */
    static long zeroPlateauEnd(Point lastReading, Point nextReading) {
        return lastReading != null && lastReading.remaining == 0 && renewed(lastReading, nextReading)
                ? lastReading.reset : 0L;
    }

    static boolean renewed(Point left, Point right) {
        // Mark a past renewal only when two distinct active windows actually bracket it.
        return left != null && right != null && right.reset > left.reset
                && left.reset <= right.observed && right.observed > left.observed;
    }
}
