package fr.widget.quotas;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

final class QuotaTiming {
    private static final long STALE_MS = TimeUnit.MINUTES.toMillis(30);
    private static final long NOTIFY_MAX_LAG_MS = TimeUnit.HOURS.toMillis(1);
    private QuotaTiming() {}

    static boolean stale(long sampledAt, long now) {
        return sampledAt <= 0 || sampledAt > now || now - sampledAt >= STALE_MS;
    }

    static String observedAt(long sampledAt, long now, boolean compact) {
        return observedAt(sampledAt, now, compact, Locale.getDefault());
    }

    static String observedAt(long sampledAt, long now, boolean compact, Locale locale) {
        return date(sampledAt, sameDay(sampledAt, now) ? "HH:mm"
                : compact ? compactDate(locale) + " HH:mm" : longDate(locale), locale);
    }

    // Compatibility for compact callers that already supply a valid future deadline.
    static String reset(long deadline, long now, boolean compact) {
        return resetTime(deadline, now, compact, Locale.getDefault());
    }

    static String resetTime(long deadline, long now, boolean compact, Locale locale) {
        if (deadline <= now || deadline <= 0) return "";
        return date(deadline, sameDay(deadline, now) ? "HH:mm"
                : compact ? compactDate(locale) + " · HH:mm" : longDate(locale), locale);
    }

    static String workRecheck(long deadline, long now, boolean compact) {
        return workRecheck(deadline, now, compact, Locale.getDefault());
    }

    static String workRecheck(long deadline, long now, boolean compact, Locale locale) {
        if (sameDay(deadline, now)) return date(deadline, "HH:mm", locale);
        return date(deadline, compact ? compactDate(locale) + " HH:mm" : longDate(locale), locale);
    }

    private static String compactDate(Locale locale) {
        return "fr".equals(locale.getLanguage()) ? "d/M" : "M/d";
    }

    private static String longDate(Locale locale) {
        return "fr".equals(locale.getLanguage()) ? "EEE d MMM, HH:mm" : "EEE, MMM d, HH:mm";
    }

    static boolean confirmedReset(long previousRead, long previousEnd, long newEnd,
                                  Integer remaining, long currentRead) {
        return previousRead > 0 && previousRead < previousEnd && previousEnd <= currentRead
                && currentRead - previousEnd <= NOTIFY_MAX_LAG_MS
                && newEnd > currentRead && remaining != null && remaining > 0;
    }

    static boolean sameDay(long left, long right) {
        return date(left, "yyyy-MM-dd", Locale.ROOT).equals(date(right, "yyyy-MM-dd", Locale.ROOT));
    }

    private static String date(long at, String format, Locale locale) {
        Locale supported = "fr".equals(locale.getLanguage()) ? Locale.FRANCE : Locale.ENGLISH;
        return new SimpleDateFormat(format, supported).format(new Date(at));
    }
}
