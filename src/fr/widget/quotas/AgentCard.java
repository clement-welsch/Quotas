package fr.widget.quotas;

import android.content.Context;
import android.view.View;
import android.widget.RemoteViews;

import java.util.List;

final class AgentCard {
    private AgentCard() {}

    static RemoteViews render(Context context, QuotaSnapshot snapshot, int layout, AgentProvider provider) {
        RemoteViews view = new RemoteViews(context.getPackageName(), layout);
        view.setTextViewText(R.id.provider_name, context.getString(provider.name));
        view.setImageViewResource(R.id.provider_icon, provider.icon);
        boolean compact = layout == R.layout.quota_widget_compact;
        if (!compact) {
            view.removeAllViews(R.id.extra_rows);
            view.setViewVisibility(R.id.extra_rows, View.GONE);
        }
        if (snapshot.state == QuotaSnapshot.State.UNAVAILABLE) {
            view.setTextViewText(R.id.source_status, context.getString(R.string.source_unavailable));
            view.setViewVisibility(R.id.source_status, View.VISIBLE);
            for (int id : new int[]{R.id.five_row, R.id.week_row, R.id.status, R.id.refresh}) {
                view.setViewVisibility(id, View.GONE);
            }
            return view;
        }
        view.setViewVisibility(R.id.status, View.VISIBLE);
        view.setViewVisibility(R.id.refresh, View.VISIBLE);
        long now = System.currentTimeMillis();
        String status = QuotaLabels.status(context, provider, snapshot, compact, now);
        boolean reconnect = snapshot.state == QuotaSnapshot.State.RECONNECT_REQUIRED;
        boolean refreshFailed = snapshot.state == QuotaSnapshot.State.FAILED;
        boolean warning = reconnect || refreshFailed;
        view.setTextColor(R.id.status, context.getColor(warning ? R.color.quota_attention : R.color.widget_metadata));
        view.setInt(R.id.status, "setMaxLines", compact ? (warning ? 2 : 1) : Integer.MAX_VALUE);
        view.setImageViewResource(R.id.refresh, reconnect ? R.drawable.ic_codex_reconnect : R.drawable.refresh);
        CodexWorkWindow workWindow = provider == AgentProvider.CODEX ? CodexWorkWindow.read(snapshot, now) : null;
        boolean offline = refreshFailed && snapshot.failureReason == QuotaSnapshot.FailureReason.OFFLINE;
        if (workWindow == null || offline) {
            view.setTextViewText(R.id.status, status);
            view.setContentDescription(R.id.status,
                    refreshFailed && compact ? QuotaLabels.status(context, provider, snapshot, false, now) : status);
        } else {
            view.setTextViewText(R.id.status, QuotaLabels.workWindow(context, workWindow, compact, now));
            view.setContentDescription(R.id.status, QuotaLabels.workWindow(context, workWindow, false, now)
                    + ". " + QuotaLabels.status(context, provider, snapshot, false, now));
        }
        List<QuotaMetric> rows = snapshot.rows(compact);
        show(context, view, rows.isEmpty() ? null : rows.get(0), compact, now, R.id.five_row,
                R.id.five_label, R.id.five_bar, R.id.five_value, R.id.five_reset);
        show(context, view, rows.size() < 2 ? null : rows.get(1), compact, now, R.id.week_row,
                R.id.week_label, R.id.week_bar, R.id.week_value, R.id.week_reset);
        if (!compact && rows.size() > 2) {
            RemoteViews extra = new RemoteViews(context.getPackageName(), R.layout.quota_metric_extra);
            show(context, extra, rows.get(2), false, now, R.id.extra_row,
                    R.id.extra_label, R.id.extra_bar, R.id.extra_value, R.id.extra_reset);
            view.addView(R.id.extra_rows, extra);
            view.setViewVisibility(R.id.extra_rows, View.VISIBLE);
        }
        boolean noWindows = snapshot.observedAt != 0 && rows.isEmpty()
                && snapshot.state != QuotaSnapshot.State.DISCONNECTED;
        view.setViewVisibility(R.id.source_status, noWindows ? View.VISIBLE : View.GONE);
        view.setTextViewText(R.id.source_status, context.getString(provider.emptySource));
        view.setContentDescription(R.id.refresh, context.getString(
                snapshot.state == QuotaSnapshot.State.RECONNECT_REQUIRED ? R.string.codex_reconnect_action
                        : snapshot.state == QuotaSnapshot.State.DISCONNECTED ? R.string.open_app : R.string.refresh));
        return view;
    }

    // Copilot reports consumption, not a balance. Reuse the widget layouts without a meter or reset date.
    static RemoteViews renderCopilot(Context context, CopilotStore.Reading reading, boolean compact) {
        RemoteViews view = new RemoteViews(context.getPackageName(),
                compact ? R.layout.quota_widget_compact : R.layout.quota_widget);
        view.setTextViewText(R.id.provider_name, context.getString(R.string.copilot_name));
        view.setImageViewResource(R.id.provider_icon, R.drawable.provider_copilot);
        view.setViewVisibility(R.id.widget_brand, View.GONE);
        view.setViewVisibility(R.id.provider_chevron, View.GONE);
        view.setContentDescription(R.id.provider_selector, context.getString(R.string.copilot_name));
        view.setViewVisibility(R.id.week_row, View.GONE);
        view.setViewVisibility(R.id.five_bar, View.GONE);
        view.setViewVisibility(R.id.five_reset, View.GONE);
        if (!compact) view.setViewVisibility(R.id.extra_rows, View.GONE);
        boolean hasAmount = reading.quantity != null;
        view.setViewVisibility(R.id.five_row, hasAmount ? View.VISIBLE : View.GONE);
        if (hasAmount) {
            QuotaMetric metric = new QuotaMetric("monthly", 0, reading.quantity, null,
                    QuotaMetric.Unit.CREDITS, QuotaMetric.Direction.USED, 0);
            view.setTextViewText(R.id.five_label, context.getString(R.string.monthly));
            view.setTextViewText(R.id.five_value, QuotaLabels.amount(context, metric, null));
        }
        boolean empty = reading.configured && reading.observed > 0 && !hasAmount;
        view.setViewVisibility(R.id.source_status, empty ? View.VISIBLE : View.GONE);
        if (empty) view.setTextViewText(R.id.source_status, context.getString(R.string.copilot_empty));
        long now = System.currentTimeMillis();
        String status;
        if (!reading.configured) status = context.getString(R.string.copilot_connect);
        else if (reading.observed == 0) status = context.getString(reading.error == 2 ? R.string.copilot_auth_failed
                : reading.error == 1 ? R.string.copilot_failed : R.string.copilot_pending);
        else {
            String seen = QuotaLabels.observedAt(context, reading.observed, now, compact);
            int kind = reading.error == 2 ? R.string.copilot_auth_cache
                    : reading.error == 1 || QuotaTiming.stale(reading.observed, now)
                            ? R.string.copilot_cache : R.string.copilot_seen;
            status = context.getString(kind, seen);
        }
        view.setViewVisibility(R.id.status, View.VISIBLE);
        view.setTextViewText(R.id.status, status);
        view.setContentDescription(R.id.status, status);
        view.setViewVisibility(R.id.refresh, View.VISIBLE);
        view.setContentDescription(R.id.refresh,
                context.getString(reading.configured ? R.string.copilot_refresh : R.string.copilot_connect));
        return view;
    }

    private static void show(Context context, RemoteViews view, QuotaMetric metric,
                             boolean compact, long now, int row, int label, int bar, int value, int reset) {
        view.setViewVisibility(row, metric == null ? View.GONE : View.VISIBLE);
        view.removeAllViews(bar);
        if (metric == null) return;
        // The launcher can reuse this layout after Copilot hid the meter and reset text.
        view.setViewVisibility(bar, View.VISIBLE);
        view.setViewVisibility(reset, View.VISIBLE);
        view.setTextViewText(label, QuotaLabels.metric(context, metric));
        Integer remaining = metric.remainingPercent();
        RemoteViews meter = new RemoteViews(context.getPackageName(), meterLayout(remaining));
        if (remaining != null && remaining > 0) meter.setProgressBar(R.id.quota_meter, 100, remaining, false);
        view.addView(bar, meter);
        view.setTextViewText(value, QuotaLabels.amount(context, metric, remaining));
        String resetText = QuotaLabels.reset(context, metric.resetMillis, now, compact);
        String resetDescription = compact ? QuotaLabels.reset(context, metric.resetMillis, now, false) : resetText;
        if (!metric.hasAmount()) {
            String unavailable = context.getString(R.string.quota_unavailable);
            resetDescription = metric.hasResetTime() ? unavailable + " · " + resetDescription : unavailable;
            resetText = compact ? unavailable : resetDescription;
        }
        view.setTextViewText(reset, resetText);
        view.setContentDescription(reset, resetDescription);
    }

    static int meterLayout(Integer remaining) {
        switch (QuotaTone.forRemaining(remaining)) {
            case NORMAL: return R.layout.meter_normal;
            case ATTENTION: return R.layout.meter_attention;
            case CRITICAL: return R.layout.meter_critical;
            case DEPLETED: return R.layout.meter_depleted;
            default: return R.layout.meter_unavailable;
        }
    }
}
