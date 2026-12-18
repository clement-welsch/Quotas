package fr.widget.quotas;

import android.content.Context;
import android.content.SharedPreferences;

final class SettingsPreferences {
    private SettingsPreferences() {}
    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }
    static boolean notifications(Context context) { return prefs(context).getBoolean("notifications", true); }
    static void setNotifications(Context context, boolean value) { prefs(context).edit().putBoolean("notifications", value).apply(); }
    static int quietStart(Context context) { return prefs(context).getInt("quiet_start", -1); }
    static int quietEnd(Context context) { return prefs(context).getInt("quiet_end", -1); }
    static void setQuiet(Context context, int start, int end) {
        prefs(context).edit().putInt("quiet_start", start).putInt("quiet_end", end).apply();
    }
    static boolean quietNow(Context context) {
        java.util.Calendar now = java.util.Calendar.getInstance();
        return SettingsPolicy.quiet(now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE),
                quietStart(context), quietEnd(context));
    }
    static int refreshMinutes(Context context) {
        return SettingsPolicy.refreshMinutes(prefs(context).getInt("refresh_minutes", 15));
    }
    static void setRefreshMinutes(Context context, int value) {
        prefs(context).edit().putInt("refresh_minutes", SettingsPolicy.refreshMinutes(value)).apply();
        QuotaWidget.render(context);
    }
}
