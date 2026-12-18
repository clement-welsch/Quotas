package fr.widget.quotas;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

final class ResetNotifications {
    private static final String CHANNEL = "codex_resets";
    private static final String ENABLED = "enabled";
    private static final String PREFS = "reset_notifications";

    private ResetNotifications() {}

    static boolean enabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ENABLED, false);
    }

    static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, enabled).apply();
        if (enabled) manager(context).createNotificationChannel(new NotificationChannel(
                CHANNEL, context.getString(R.string.reset_channel), NotificationManager.IMPORTANCE_DEFAULT));
    }

    static boolean allowed(Context context) {
        NotificationManager manager = manager(context);
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
        return manager.areNotificationsEnabled()
                && (channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE);
    }

    static void afterSuccessfulRefresh(Context context, QuotaState previous, QuotaState current) {
        if (!enabled(context) || !allowed(context) || !SettingsPreferences.notifications(context)
                || SettingsPreferences.quietNow(context)) return;
        // Never allow notifications to turn a successful quota read into a failure.
        StringBuilder labels = new StringBuilder();
        for (QuotaMetric next : current.windows) {
            for (QuotaMetric prior : previous.windows) {
                if (prior.windowMinutes != next.windowMinutes || !QuotaTiming.confirmedReset(previous.updatedAt,
                        prior.resetMillis, next.resetMillis, next.remainingPercent(), current.updatedAt)) continue;
                if (labels.length() > 0) labels.append(" · ");
                labels.append(QuotaLabels.metric(context, next));
                break;
            }
        }
        if (labels.length() == 0) return;
        PendingIntent open = PendingIntent.getActivity(context, 0,
                new Intent(context, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.launcher_mono)
                .setContentTitle(context.getString(R.string.reset_notification_title))
                .setContentText(context.getString(R.string.reset_notification_body, labels.toString()))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(open).setAutoCancel(true).build();
        try {
            manager(context).notify(28, notification);
        } catch (SecurityException ignored) {
            // Permission may have been revoked since allowed() was checked.
        }
    }

    static void relocalize(Context context) {
        NotificationManager manager = manager(context);
        NotificationChannel existing = manager.getNotificationChannel(CHANNEL);
        String label = context.getString(R.string.reset_channel);
        if (existing == null || label.contentEquals(existing.getName())) return;
        existing.setName(label);
        manager.createNotificationChannel(existing);
    }

    private static NotificationManager manager(Context context) {
        return context.getSystemService(NotificationManager.class);
    }
}
