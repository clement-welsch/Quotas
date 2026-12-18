package fr.widget.quotas;

import android.content.Context;
import android.content.SharedPreferences;

final class CodexThresholdPreference {
    static final int MIN = 1;
    static final int MAX = 99;
    static final int DEFAULT = 20;
    private static final String KEY = "remaining_percent";
    private static final String INDEPENDENT = "independent_windows";

    private CodexThresholdPreference() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("threshold_notifications", Context.MODE_PRIVATE);
    }

    private static String key(int window) { return KEY + "_" + window; }

    private static boolean valid(int value) { return value >= MIN && value <= MAX; }

    static boolean independent(Context context) {
        SharedPreferences prefs = prefs(context);
        // Existing explicitly configured overrides retain their effective behavior on upgrade.
        return prefs.getBoolean(INDEPENDENT,
                prefs.contains(key(QuotaThreshold.FIVE_HOUR_MINUTES))
                || prefs.contains(key(QuotaThreshold.WEEK_MINUTES)));
    }

    static int shared(Context context) {
        int value = prefs(context).getInt(KEY, DEFAULT);
        return valid(value) ? value : DEFAULT;
    }

    static int separate(Context context, int window) {
        int fallback = shared(context);
        int value = prefs(context).getInt(key(window), fallback);
        return valid(value) ? value : fallback;
    }

    static int read(Context context, int window) {
        return independent(context) ? separate(context, window) : shared(context);
    }

    static void save(Context context, int window, int value) {
        if (QuotaThreshold.supported(window) && valid(value)) {
            String target = independent(context) ? key(window) : KEY;
            prefs(context).edit().putInt(target, value).apply();
        }
    }

    static void saveSettings(Context context, boolean independent, int common, int five, int week) {
        SharedPreferences.Editor editor = prefs(context).edit().putBoolean(INDEPENDENT, independent);
        if (independent) {
            saveSeparate(editor, QuotaThreshold.FIVE_HOUR_MINUTES, five);
            saveSeparate(editor, QuotaThreshold.WEEK_MINUTES, week);
        } else if (valid(common)) {
            editor.putInt(KEY, common);
        }
        editor.apply();
    }

    private static void saveSeparate(SharedPreferences.Editor editor, int window, int value) {
        if (valid(value)) editor.putInt(key(window), value);
    }
}
