package fr.widget.quotas;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

public final class QuotaHistoryTest {
    private static final long MINUTE = 60_000L;
    private static final long NOW = 2_000_000_000L;
    private static final long RESET = NOW + 80 * MINUTE;
    private static int cases;

    public static void main(String[] args) throws Exception {
        QuotaHistory.Sample first = capture(NOW, metric(10080, 31, RESET + 1000), metric(300, 28, RESET));
        check(first.five.remaining == 72 && first.week.remaining == 69, "windows identified by duration");
        check(first.five.reset == RESET && first.five.observed == NOW, "timings retained");
        check(capture(NOW, metric(300, 100, RESET)).five.remaining == 0, "exhaustion is a real observation");
        check(capture(NOW, metric(300, 0, RESET)).five.remaining == 100, "full quota");
        check(capture(NOW, metric(300, 35, NOW), metric(10080, 41, RESET)).five == null,
                "expired window does not suppress valid weekly sample");
        check(capture(NOW, metric(300, Double.NaN, RESET)).five == null, "unknown amount");
        check(capture(NOW, metric(300, 3, 0)).five == null, "unknown expiry");
        check(capture(NOW, metric(60, 10, RESET)).point(60) == null, "unsupported windows not charted");

        QuotaHistory.Sample second = capture(NOW + 15 * MINUTE, metric(300, 33, RESET));
        check(second.week == null && second.five.remaining == 67, "one missing window left blank");
        check(QuotaHistory.connected(first.five, second.five), "adjacent samples in same window");
        check(!QuotaHistory.connected(first.week, second.week), "missing value interrupts line");
        check(!QuotaHistory.connected(first.five, QuotaHistory.Point.of(NOW + 30 * MINUTE, RESET, 72)),
                "missed reading interrupts line");
        QuotaHistory.Point shifted = QuotaHistory.Point.of(NOW + 20 * MINUTE, RESET + 2, 73);
        check(!QuotaHistory.connected(first.five, shifted), "changed expiry breaks old segment");
        check(!QuotaHistory.renewed(first.five, shifted), "changed expiry before deadline is not a renewal");
        QuotaHistory.Point renew = QuotaHistory.Point.of(RESET + MINUTE, RESET + 300 * MINUTE, 98);
        check(!QuotaHistory.connected(first.five, renew), "confirmed renewal not linked as gain");
        check(QuotaHistory.renewed(first.five, renew), "old and new window confirm renewal");
        check(!QuotaHistory.renewed(null, renew), "no inferred renewal without older reading");
        check(!QuotaHistory.connected(second.five, first.five), "never join out-of-order readings");

        String saved = QuotaHistoryStore.record("[]", Arrays.asList(metric(300, 28, RESET)), NOW);
        saved = QuotaHistoryStore.record(saved, Arrays.asList(metric(300, 35, RESET), metric(10080, 40, RESET)),
                NOW + 15 * MINUTE);
        List<QuotaHistory.Sample> restored = QuotaHistoryStore.load(saved, NOW + 15 * MINUTE);
        check(restored.size() == 2 && restored.get(0).five.remaining == 72, "successive reads round-trip");
        check(restored.get(0).week == null && restored.get(1).week.remaining == 60, "nulls round-trip");
        check(QuotaHistoryStore.load(saved, NOW - MINUTE).isEmpty(), "future points filtered on clock change");
        check(QuotaHistoryStore.load(saved, NOW + QuotaHistory.RANGE + 16 * MINUTE).isEmpty(), "view never exceeds 24 h");
        check(QuotaHistoryStore.load("bad history", NOW).isEmpty(), "corrupted history isolated from cache");
        check(QuotaHistoryStore.load("[]", NOW).isEmpty(), "fresh account has no samples");
        check(QuotaHistoryStore.load(QuotaHistoryStore.record(saved, Arrays.asList(metric(300, 42, RESET)),
                NOW + 15 * MINUTE), NOW + 15 * MINUTE).get(1).five.remaining == 58, "replace same timestamp");
        List<QuotaHistory.Sample> many = new ArrayList<>();
        for (int i = 1; i <= QuotaHistory.MAX_SAMPLES + 100; i++) many.add(capture(NOW + i, metric(300, 25, RESET)));
        check(QuotaHistory.recent(many, NOW + many.size(), QuotaHistory.WEEK_RANGE).size() == QuotaHistory.MAX_SAMPLES,
                "retention cap");
        long later = NOW + 2 * QuotaHistory.RANGE;
        String more = QuotaHistoryStore.record(saved, Arrays.asList(metric(300, 20, later + MINUTE)), later);
        check(QuotaHistoryStore.load(more, later).size() == 1, "24 h filter stays independent");
        List<QuotaHistory.Sample> weekHistory = QuotaHistoryStore.load(more, later, QuotaHistory.WEEK_RANGE);
        check(weekHistory.size() == 3 && weekHistory.get(0).observed == NOW, "existing JSON and older readings retained");
        check(weekHistory.get(0).week == null, "missing window stays missing");
        check(QuotaHistory.renewed(weekHistory.get(1).five, weekHistory.get(2).five), "renewals preserved across days");
        check(!QuotaHistory.connected(weekHistory.get(1).five, weekHistory.get(2).five), "no fictitious line across missing days");
        check(QuotaHistory.append(Collections.singletonList(first), capture(NOW + QuotaHistory.WEEK_RANGE))
                .size() == 2, "exact week boundary included");
        check(QuotaHistory.append(Collections.singletonList(first), capture(NOW + QuotaHistory.WEEK_RANGE + 1))
                .size() == 1, "successful write prunes outside rolling seven days");
        String burst = QuotaHistoryStore.encode(many);
        check(QuotaHistoryStore.decode(burst).get(0).observed == NOW + 101, "decoder retains the newest rows");
        List<Long> midnights = QuotaHistory.localMidnights(1_774_870_000_000L, TimeZone.getTimeZone("Europe/Paris"));
        boolean shortDay = false;
        for (int i = 1; i < midnights.size(); i++) {
            if (midnights.get(i - 1) - midnights.get(i) == 23 * 60 * MINUTE) shortDay = true;
        }
        check(midnights.size() == 7 && shortDay, "axis follows local midnight through spring DST");
        System.out.println(cases + " Codex history tests passed");
    }

    private static QuotaHistory.Sample capture(long time, QuotaMetric... metrics) {
        return QuotaHistory.capture(Arrays.asList(metrics), time);
    }

    private static QuotaMetric metric(int duration, double used, long end) {
        return new QuotaMetric("fixture", duration, used, null,
                QuotaMetric.Unit.PERCENT, QuotaMetric.Direction.USED, end);
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
        cases++;
    }
}
