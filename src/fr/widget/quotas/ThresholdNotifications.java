package fr.widget.quotas;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.List;

final class ThresholdNotifications {
    private static final String CHANNEL = "codex_low_quota";
    private static final String PREFS = "threshold_notifications";
    private static final String ENABLED = "enabled";

    private ThresholdNotifications() {}

    static boolean enabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ENABLED, false);
    }

    static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, enabled).apply();
        if (enabled) manager(context).createNotificationChannel(new NotificationChannel(
                CHANNEL, context.getString(R.string.threshold_channel), NotificationManager.IMPORTANCE_DEFAULT));
    }

    static boolean allowed(Context context) {
        NotificationManager manager = manager(context);
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
        return manager.areNotificationsEnabled()
                && channel != null && channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    // Only called by QuotaState after saving a successful App Server read, on the serialized account worker.
    static void afterSuccessfulRead(Context context, List<QuotaMetric> windows, long observedAt) {
        if (!enabled(context) || !allowed(context) || !SettingsPreferences.notifications(context)) return;
        // Kept with the account cache so logout clears markers but preserves the user's opt-in.
        SharedPreferences store = QuotaState.preferences(context);
        long now = System.currentTimeMillis();
        for (QuotaMetric metric : windows) {
            int threshold = CodexThresholdPreference.read(context, metric.windowMinutes);
            String key = "thresholdAlertedReset_" + metric.windowMinutes;
            if (!QuotaThreshold.shouldNotify(metric, observedAt, now, store.getLong(key, 0), threshold)) continue;
            if (!enabled(context) || !SettingsPreferences.notifications(context)) return;
            if (SettingsPreferences.quietNow(context)) {
                store.edit().putLong(key, metric.resetMillis).apply();
                continue;
            }
            PendingIntent open = PendingIntent.getActivity(context, 0,
                    new Intent(context, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
            Notification notification = new Notification.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.launcher_mono)
                    .setContentTitle(context.getString(R.string.threshold_title))
                    .setContentText(context.getString(R.string.threshold_body,
                            QuotaLabels.metric(context, metric), metric.remainingPercent()))
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setContentIntent(open).setAutoCancel(true).build();
            try {
                int id = metric.windowMinutes == QuotaThreshold.FIVE_HOUR_MINUTES ? 29 : 30;
                manager(context).notify(id, notification);
                store.edit().putLong(key, metric.resetMillis).apply();
            } catch (SecurityException ignored) {
                // Permission may have been revoked since allowed() was checked.
            }
        }
    }

    static void relocalize(Context context) {
        NotificationManager manager = manager(context);
        NotificationChannel existing = manager.getNotificationChannel(CHANNEL);
        String label = context.getString(R.string.threshold_channel);
        if (existing == null || label.contentEquals(existing.getName())) return;
        existing.setName(label);
        manager.createNotificationChannel(existing);
    }

    private static NotificationManager manager(Context context) {
        return context.getSystemService(NotificationManager.class);
    }
}
