package fr.widget.quotas;

import java.util.Arrays;

public final class QuotaHistoryHourTest {
    private static final long MINUTE = 60_000L;
    private static final long NOW = 600 * MINUTE;
    private static final long RESET = NOW + 120 * MINUTE;
    private static int checked;

    private static QuotaHistory.Sample sample(int ago, Integer five, Integer weekly) {
        long observed = NOW - ago * MINUTE;
        return new QuotaHistory.Sample(observed, five == null ? null : QuotaHistory.Point.of(observed, RESET, five),
                weekly == null ? null : QuotaHistory.Point.of(observed, RESET, weekly));
    }

    private static QuotaHistoryHour five(QuotaHistory.Sample... samples) {
        return QuotaHistoryHour.calculate(Arrays.asList(samples), QuotaHistory.FIVE_HOURS, NOW);
    }

    private static void expect(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
        checked++;
    }

    public static void main(String[] args) {
        QuotaHistory.Sample first = sample(60, 78, 99);
        QuotaHistory.Sample before = sample(50, 74, 95);
        QuotaHistory.Sample after = sample(35, 62, 94);
        QuotaHistory.Sample bridge = sample(16, 62, 94);
        QuotaHistory.Sample last = sample(0, 60, 93);
        QuotaHistoryHour hour = five(sample(61, 100, 100), first, before, after, bridge, last, sample(-1, 0, 0));
        expect(hour.first == first.five && hour.last == last.five && hour.change() == -18, "hour bounds and net change");
        expect(hour.largestDrop() == 12 && hour.highlights(before.five, after.five), "largest real pair");
        expect(!hour.highlights(after.five, last.five), "no synthetic highlight");
        QuotaHistoryHour weekly = QuotaHistoryHour.calculate(Arrays.asList(first, before, after, bridge, last),
                QuotaHistory.WEEKLY, NOW);
        expect(weekly.change() == -6 && weekly.largestDrop() == 4 && weekly.highlights(first.week, before.week),
                "weekly tab isolated");

        QuotaHistory.Sample resumed = sample(5, 55, 60);
        hour = five(before, after, resumed, last);
        expect(hour.first == resumed.five && hour.change() == 5 && hour.largestDrop() == 0, "cannot bridge missing time");
        expect(five(sample(30, 78, 99), last) == null, "30 minute gap breaks even at boundary");
        expect(five(sample(15, 50, 90), sample(0, null, 85)) == null, "latest missing quota");
        expect(five(sample(15, 50, 90), sample(10, null, 85), last) == null, "missing sample breaks series");
        long oldTime = NOW - 15 * MINUTE;
        QuotaHistory.Sample old = new QuotaHistory.Sample(oldTime, QuotaHistory.Point.of(oldTime, NOW-1, 0), null);
        expect(five(old, last) == null, "renewal does not count as consumption or recovery");
        hour = five(old, resumed, last);
        expect(hour.first == resumed.five && hour.change() == 5, "resume from confirmed new window");
        expect(five(sample(61, 70, 90), sample(62, 80, 90)) == null, "all readings stale");
        expect(five() == null && five(first) == null, "zero or one real reading");
        hour = five(sample(20, 0, 10), sample(8, 0, 10), sample(0, 0, 10));
        expect(hour.change() == 0 && hour.largestDrop() == 0 && !hour.highlights(null, null), "zero plateau is not a drop");
        QuotaHistory.Sample tiedStart = sample(10, 78, 87);
        QuotaHistory.Sample tiedEnd = sample(0, 75, 85);
        hour = five(sample(20, 81, 90), tiedStart, tiedEnd);
        expect(hour.largestDrop() == 3 && hour.highlights(tiedStart.five, tiedEnd.five), "latest tied drop wins");
        System.out.println("QuotaHistoryHourTest: " + checked + " checks passed");
    }
}
