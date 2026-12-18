package fr.widget.quotas;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.ComponentName;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;
import java.util.LinkedHashMap;
import java.util.Map;

/** Dedicated demo component; never schedules real provider refreshes. */
public final class DemoWidget extends AppWidgetProvider {
    private static final String REFRESH_DEMO = "fr.widget.quotas.action.REFRESH_DEMO";

    static RemoteViews card(Context context, boolean compact, long now) {
        RemoteViews view = AgentCard.render(context, DemoData.snapshot(now),
                compact ? R.layout.quota_widget_compact : R.layout.quota_widget, AgentProvider.CODEX);
        String label = context.getString(R.string.demo_label);
        view.setTextViewText(R.id.provider_name, label);
        view.setTextColor(R.id.provider_name, context.getColor(R.color.demo_widget_red));
        view.setImageViewResource(R.id.provider_icon, R.drawable.demo_widget_icon);
        view.setInt(R.id.widget_root, "setBackgroundResource", R.drawable.demo_widget_background);
        int horizontal = context.getResources().getDimensionPixelSize(compact ? R.dimen.space_sm : R.dimen.space_lg);
        int vertical = compact ? Math.round(3 * context.getResources().getDisplayMetrics().density)
                : context.getResources().getDimensionPixelSize(R.dimen.space_md);
        view.setViewPadding(R.id.widget_root, horizontal, vertical, horizontal, vertical);
        view.setContentDescription(R.id.provider_selector, label);
        view.setTextViewText(R.id.status, context.getString(R.string.demo_widget_fixture));
        view.setContentDescription(R.id.status, context.getString(R.string.demo_widget_fixture));
        view.setViewVisibility(R.id.refresh, View.GONE);
        view.setViewVisibility(R.id.provider_chevron, View.GONE);
        return view;
    }

    private static RemoteViews clickable(Context context, int id, boolean compact, long now) {
        RemoteViews view = card(context, compact, now);
        PendingIntent open = PendingIntent.getActivity(context, id,
                new Intent(context, DemoActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        view.setOnClickPendingIntent(R.id.widget_root, open);
        view.setOnClickPendingIntent(R.id.provider_selector, open);
        Intent refresh = new Intent(context, DemoWidget.class).setAction(REFRESH_DEMO)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        PendingIntent refreshDemo = PendingIntent.getBroadcast(context, id, refresh,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        view.setViewVisibility(R.id.refresh, View.VISIBLE);
        view.setContentDescription(R.id.refresh, context.getString(R.string.demo_refresh));
        view.setOnClickPendingIntent(R.id.refresh, refreshDemo);
        return view;
    }

    static void renderLocale(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (int id : manager.getAppWidgetIds(new ComponentName(context, DemoWidget.class))) {
            update(context, manager, id, manager.getAppWidgetOptions(id));
        }
    }

    private static void update(Context context, AppWidgetManager manager, int id, Bundle options) {
        long now = System.currentTimeMillis();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && options.containsKey(AppWidgetManager.OPTION_APPWIDGET_SIZES)) {
            Map<SizeF, RemoteViews> sizes = new LinkedHashMap<>();
            sizes.put(new SizeF(210, 120), clickable(context, id, true, now));
            sizes.put(new SizeF(240, 196), clickable(context, id, false, now));
            manager.updateAppWidget(id, new RemoteViews(sizes));
        } else {
            boolean large = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) >= 240
                    && options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) >= 196;
            manager.updateAppWidget(id, clickable(context, id, !large, now));
        }
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (!REFRESH_DEMO.equals(intent.getAction())) {
            super.onReceive(context, intent);
            return;
        }
        int id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        AppWidgetProviderInfo info = manager.getAppWidgetInfo(id);
        if (info != null && new ComponentName(context, DemoWidget.class).equals(info.provider)) {
            update(context, manager, id, manager.getAppWidgetOptions(id));
        }
    }

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) update(context, manager, id, manager.getAppWidgetOptions(id));
    }

    @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        update(context, manager, id, options);
    }
}
