package fr.widget.quotas;

import android.content.Context;

import java.text.NumberFormat;
import java.util.Locale;

final class QuotaLabels {
    private QuotaLabels() {}

    // Match Android's actual string fallback, including unsupported system locales.
    static Locale locale(Context context) {
        return Locale.forLanguageTag(context.getString(R.string.widget_format_locale));
    }

    static String observedAt(Context context, long at, long now, boolean compact) {
        return QuotaTiming.observedAt(at, now, compact, locale(context));
    }

    static String reset(Context context, long deadline, long now, boolean compact) {
        if (deadline <= 0) return context.getString(compact
                ? R.string.widget_reset_unknown_short : R.string.widget_reset_unknown);
        if (deadline <= now) return context.getString(compact
                ? R.string.widget_reset_elapsed_short : R.string.widget_reset_elapsed);
        String time = QuotaTiming.resetTime(deadline, now, compact, locale(context));
        return compact ? time : context.getString(R.string.widget_reset_at, time);
    }

    static int toneColor(QuotaTone tone) {
        switch (tone) {
            case NORMAL: return R.color.quota_normal;
            case ATTENTION: return R.color.quota_attention;
            case CRITICAL: return R.color.quota_critical;
            case DEPLETED: return R.color.quota_depleted;
            default: return R.color.text_secondary;
        }
    }

    static String metric(Context context, QuotaMetric metric) {
        int minutes = metric.windowMinutes;
        if ("monthly".equals(metric.id)) return context.getString(R.string.monthly);
        if (minutes == 10080) return context.getString(R.string.weekly);
        if (minutes <= 0) return context.getString(R.string.quota_unavailable);
        if (minutes % 1440 == 0) return context.getString(R.string.widget_duration_days, minutes / 1440);
        if (minutes % 60 == 0) return context.getString(R.string.widget_duration_hours, minutes / 60);
        if (minutes < 60) return context.getString(R.string.widget_duration_minutes, minutes);
        return context.getString(R.string.widget_duration_hours_minutes, minutes / 60, minutes % 60);
    }

    static String amount(Context context, QuotaMetric metric, Integer remaining) {
        if (metric.unit == QuotaMetric.Unit.PERCENT && remaining != null) return context.getString(R.string.codex_quick_percent, remaining);
        if (!metric.hasAmount() || metric.unit == QuotaMetric.Unit.PERCENT) return context.getString(R.string.dash);
        NumberFormat number = NumberFormat.getNumberInstance(locale(context));
        number.setMaximumFractionDigits(2);
        String quantity = number.format(metric.amount);
        if (metric.capacity != null && Double.isFinite(metric.capacity) && metric.capacity > 0) {
            quantity += " / " + number.format(metric.capacity);
        }
        int unit = metric.unit == QuotaMetric.Unit.CREDITS ? R.string.unit_credits : R.string.unit_requests;
        int direction = metric.direction == QuotaMetric.Direction.USED
                ? R.string.metric_used : R.string.metric_remaining;
        return context.getString(direction, quantity, context.getString(unit));
    }

    static String workWindow(Context context, CodexWorkWindow plan, boolean compact, long now) {
        int which = plan.blocked == CodexWorkWindow.FIVE_HOUR_BLOCK ? R.string.work_window_five
                : plan.blocked == CodexWorkWindow.WEEKLY_BLOCK ? R.string.work_window_weekly
                : R.string.work_window_both;
        String label = context.getString(which);
        if (plan.recheckAt == 0) return context.getString(
                compact ? R.string.work_window_check_short : R.string.work_window_check, label);
        return context.getString(compact ? R.string.work_window_time_short : R.string.work_window_time,
                label, QuotaTiming.workRecheck(plan.recheckAt, now, compact, locale(context)));
    }

    static String status(Context context, AgentProvider provider, QuotaSnapshot snapshot, boolean compact, long now) {
        if (snapshot.state == QuotaSnapshot.State.RECONNECT_REQUIRED) {
            return context.getString(R.string.codex_reconnect_required);
        }
        if (snapshot.state == QuotaSnapshot.State.DISCONNECTED) {
            String account = context.getString(provider.accountName);
            return context.getString(compact ? R.string.account_required : R.string.open_to_connect, account);
        }
        boolean refreshing = snapshot.state == QuotaSnapshot.State.REFRESHING;
        boolean failed = snapshot.state == QuotaSnapshot.State.FAILED;
        if (failed && snapshot.failureReason != QuotaSnapshot.FailureReason.UNKNOWN) {
            return failureStatus(context, snapshot, compact, now);
        }
        if (snapshot.observedAt == 0) {
            if (refreshing) return context.getString(R.string.quota_status_refreshing_empty);
            if (failed) return context.getString(R.string.quota_status_failed_empty);
            return context.getString(compact ? R.string.quota_status_pending_short : R.string.quota_status_pending);
        }
        String time = observedAt(context, snapshot.observedAt, now, compact);
        int label;
        if (refreshing) label = compact ? R.string.quota_status_refreshing_short : R.string.quota_status_refreshing;
        else if (failed) label = compact ? R.string.quota_status_failed_short : R.string.quota_status_failed;
        else if (snapshot.stale(now)) label = compact ? R.string.quota_status_cached_short : R.string.quota_status_cached;
        else label = compact ? R.string.quota_status_seen_short : R.string.quota_status_seen;
        return context.getString(label, time);
    }

    private static String failureStatus(Context context, QuotaSnapshot snapshot, boolean compact, long now) {
        boolean offline = snapshot.failureReason == QuotaSnapshot.FailureReason.OFFLINE;
        if (snapshot.observedAt <= 0 || snapshot.observedAt > now) {
            if (offline) return context.getString(compact ? R.string.codex_failure_offline_short
                    : R.string.codex_failure_offline);
            return context.getString(compact ? R.string.codex_failure_timeout_short : R.string.codex_failure_timeout);
        }
        int label = offline
                ? (compact ? R.string.codex_failure_offline_cached_short
                        : QuotaTiming.sameDay(snapshot.observedAt, now) ? R.string.codex_failure_offline_today
                        : R.string.codex_failure_offline_cached)
                : (compact ? R.string.codex_failure_timeout_cached_short : R.string.codex_failure_timeout_cached);
        return context.getString(label, observedAt(context, snapshot.observedAt, now, compact));
    }
}
