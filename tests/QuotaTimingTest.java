package fr.widget.quotas;

import java.time.Instant;
import java.util.Locale;
import java.util.TimeZone;

public final class QuotaTimingTest {
    private static int cases;
    private static final long MINUTE = 60_000L;

    private static void check(boolean valid, String scenario) {
        if (!valid) throw new AssertionError(scenario);
        cases++;
    }

    private static QuotaSnapshot snapshot(long reading, long reset, QuotaSnapshot.State state) {
        QuotaMetric window = new QuotaMetric("five_hours", 300, 55, null, QuotaMetric.Unit.PERCENT,
                QuotaMetric.Direction.REMAINING, reset);
        return new QuotaSnapshot(java.util.Collections.singletonList(window), state, reading,
                QuotaSnapshot.Compact.IN_ORDER);
    }

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"));
        Locale.setDefault(Locale.FRANCE);
        long now = Instant.parse("2026-12-08T17:00:00Z").toEpochMilli();
        check(!QuotaTiming.stale(now - 29 * MINUTE, now), "recent read");
        check(QuotaTiming.stale(now - 30 * MINUTE, now), "age boundary");
        check(QuotaTiming.stale(now + MINUTE, now), "clock shifted");
        check(QuotaTiming.stale(0, now), "no reading");
        check("18:00".equals(QuotaTiming.observedAt(now, now, true)), "local reading hour");
        check("19:00".equals(QuotaTiming.reset(now + 60 * MINUTE, now, true)), "reset today");
        check("19:00".equals(QuotaTiming.resetTime(now + 60 * MINUTE, now, false, Locale.FRANCE)),
                "large reset time leaves its label to Android resources");
        check("9/12 · 01:00".equals(QuotaTiming.reset(now + 7 * 60 * MINUTE, now, true)), "reset tomorrow");
        check(QuotaTiming.resetTime(now, now, true, Locale.FRANCE).isEmpty(), "elapsed reset leaves its state label to Android");
        check(QuotaTiming.resetTime(0, now, true, Locale.ENGLISH).isEmpty(), "unknown reset has no time");
        Locale russian = Locale.forLanguageTag("ru-RU");
        check("Wed, Dec 9, 01:00".equals(QuotaTiming.resetTime(now + 7 * 60 * MINUTE, now, false, russian)),
                "Russian devices use English names on fallback");
        check("9/12 · 01:00".equals(QuotaTiming.resetTime(now + 7 * 60 * MINUTE, now, true, Locale.FRANCE)),
                "French override uses day then month");
        check("12/9 01:00".equals(QuotaTiming.workRecheck(now + 7 * 60 * MINUTE, now, true, Locale.ENGLISH)),
                "English compact recheck uses month then day");
        long oldEnd = now - MINUTE, read = now - 20 * MINUTE, newEnd = now + 300 * MINUTE;
        check(QuotaTiming.confirmedReset(read, oldEnd, newEnd, 24, now), "confirmed new window");
        check(!QuotaTiming.confirmedReset(read, oldEnd, oldEnd, 24, now), "unchanged deadline");
        check(!QuotaTiming.confirmedReset(read, oldEnd, newEnd, null, now), "unknown value");
        check(!QuotaTiming.confirmedReset(read, oldEnd, newEnd, 0, now), "still depleted");
        check(!QuotaTiming.confirmedReset(0, oldEnd, newEnd, 24, now), "first read");
        check(!QuotaTiming.confirmedReset(read, now + MINUTE, newEnd, 24, now), "no early alert");
        check(!QuotaTiming.confirmedReset(read, oldEnd, newEnd, 24, now + 60 * MINUTE), "too late");
        check(!QuotaTiming.confirmedReset(now, oldEnd, newEnd, 24, now), "prior already past deadline");
        check(!QuotaTiming.confirmedReset(now, newEnd, newEnd, 24, now + MINUTE), "next refresh not duplicate");
        long lastSuccess = now - 29 * MINUTE;
        QuotaSnapshot retrying = snapshot(lastSuccess, now + MINUTE, QuotaSnapshot.State.REFRESHING);
        QuotaSnapshot failed = snapshot(lastSuccess, now + MINUTE, QuotaSnapshot.State.FAILED);
        check(!retrying.stale(now) && !failed.stale(now), "refresh status alone does not age a reading");
        check(retrying.observedAt == failed.observedAt, "both displays use the supplied successful read");
        check(retrying.stale(now + MINUTE), "age and deadline at boundary");
        check(snapshot(now, now, QuotaSnapshot.State.READY).stale(now), "elapsed reset marks recent data stale");
        check(!snapshot(now, 0, QuotaSnapshot.State.READY).stale(now), "missing deadline does not stale recent data");
        check("8/12 18:00".equals(QuotaTiming.observedAt(now, now + 7 * 60 * MINUTE, true)),
                "compact reading retains the previous date across midnight");
        System.out.println(cases + " quota timing tests passed");
    }
}
