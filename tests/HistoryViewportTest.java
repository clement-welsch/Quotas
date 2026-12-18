package fr.widget.quotas;

import java.util.Arrays;
import java.util.Collections;

public final class HistoryViewportTest {
    private static final long M = 60_000L;
    private static final long T = 1_800_000_000_000L;

    public static void main(String[] args) {
        check(HistoryViewport.recent(Collections.emptyList(), QuotaHistory.FIVE_HOURS) == null, "empty");
        QuotaHistory.Sample a = sample(T, true);
        HistoryViewport one = HistoryViewport.recent(Collections.singletonList(a), QuotaHistory.FIVE_HOURS);
        check(one.at(.5) == T && one.span() == 2 * M, "one reading centered");
        HistoryViewport recent = HistoryViewport.recent(
                Arrays.asList(sample(T - 4 * 60 * M, true), a, sample(T + 8 * M, true),
                        sample(T + 60 * M, false)), QuotaHistory.FIVE_HOURS);
        check(recent.start == T - M && recent.end == T + 9 * M, "fit selected quota, ignore idle time");
        check(recent.tickInterval() == 2 * M, "time ticks adapt");
        HistoryViewport day = new HistoryViewport(T - 24 * 60 * M, T);
        HistoryViewport zoom = day.scaleWithin(day, 2, .75);
        check(zoom.span() == 12 * 60 * M && zoom.at(.75) == day.at(.75), "pinch focus stays anchored");
        check(zoom.scaleWithin(day, 0.1, .5).start == day.start, "zoom out cannot leave period");
        check(zoom.scaleWithin(day, Double.MAX_VALUE, 1).span() == M, "minimum zoom span");
        check(day.clamp(T + M, 5 * M).end == T, "right edge bounded");
        check(day.scaleWithin(day, Double.NaN, .5) == day, "reject invalid scale");
        HistoryViewport middle = day.scaleWithin(day, 4, .5);
        check(middle.panWithin(day, -.5).start == middle.start - middle.span() / 2, "pan earlier without changing span");
        check(middle.panWithin(day, .5).start == middle.start + middle.span() / 2, "pan later");
        check(zoom.panWithin(day, 1).end == day.end, "pan bounded on the right");
        check(zoom.panWithin(day, -1).start == day.start, "pan bounded on the left");
        System.out.println("History viewport: 13 checks passed");
    }

    private static QuotaHistory.Sample sample(long time, boolean five) {
        QuotaHistory.Point p = QuotaHistory.Point.of(time, time + 300 * M, 62);
        return new QuotaHistory.Sample(time, five ? p : null, five ? null : p);
    }

    private static void check(boolean test, String message) {
        if (!test) throw new AssertionError(message);
    }
}
