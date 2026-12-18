package fr.widget.quotas;

import android.content.Context;
import android.content.res.Configuration;
import android.os.LocaleList;
import android.icu.util.ULocale;
import android.text.format.DateFormat;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Keeps visible dates, numbers and plural rules in the language selected by Android resources. */
final class CodexScreenLocale {
    private CodexScreenLocale() {}

    static Context wrap(Context base) {
        String language = base.getString(R.string.history_format_locale);
        Locale primary = locale(base);
        Locale target = Locale.forLanguageTag(language);
        if (target.equals(primary)) return base;
        if (target.getCountry().isEmpty() && target.getLanguage().equals(primary.getLanguage())) {
            String script = target.getScript();
            if (script.isEmpty()
                    || script.equals(ULocale.addLikelySubtags(ULocale.forLocale(primary)).getScript())) {
                return base;
            }
        }
        Configuration override = new Configuration();
        override.setLocales(LocaleList.forLanguageTags(language));
        return base.createConfigurationContext(override);
    }

    static Locale locale(Context context) {
        return context.getResources().getConfiguration().getLocales().get(0);
    }

    static SimpleDateFormat axisTime(Context context) {
        // Keep a compact fixed-width 24-hour chart axis irrespective of the device’s time preference.
        return new SimpleDateFormat("HH:mm", locale(context));
    }

    static SimpleDateFormat axisDay(Context context) {
        return formatter(context, "Ed");
    }

    static SimpleDateFormat datedAxisTime(Context context) {
        return formatter(context, "MdHm");
    }

    static SimpleDateFormat time(Context context) {
        return formatter(context, timeSkeleton(context));
    }

    static String observedAt(Context context, long at, long now) {
        return formatter(context, (sameDay(at, now) ? "" : "EdMMM") + timeSkeleton(context))
                .format(new Date(at));
    }

    static String resetTime(Context context, long at, long now) {
        return formatter(context, (sameDay(at, now) ? "" : "Md") + timeSkeleton(context))
                .format(new Date(at));
    }

    private static String timeSkeleton(Context context) {
        return DateFormat.is24HourFormat(context) ? "Hm" : "hm";
    }

    private static SimpleDateFormat formatter(Context context, String skeleton) {
        Locale locale = locale(context);
        return new SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale);
    }

    private static boolean sameDay(long left, long right) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(left);
        int year = calendar.get(Calendar.YEAR);
        int day = calendar.get(Calendar.DAY_OF_YEAR);
        calendar.setTimeInMillis(right);
        return year == calendar.get(Calendar.YEAR) && day == calendar.get(Calendar.DAY_OF_YEAR);
    }
}
