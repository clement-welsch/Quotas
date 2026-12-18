package fr.widget.quotas;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.widget.RemoteViews;

import java.util.LinkedHashMap;
import java.util.Map;

public final class CopilotWidget extends AppWidgetProvider {
    private static final String REFRESH = "fr.widget.quotas.REFRESH_COPILOT";
    private static final int FLAGS = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
    private static final SizeF COMPACT = new SizeF(210, 120);
    private static final SizeF LARGE = new SizeF(240, 196);

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        render(context);
        if (CopilotStore.reading(context).observed == 0) CopilotRefreshJob.request(context);
    }

    @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        render(context);
    }

    @Override public void onDisabled(Context context) {
        render(context);
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (REFRESH.equals(intent.getAction())) {
            CopilotRefreshJob.request(context);
            return;
        }
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            render(context);
            return;
        }
        super.onReceive(context, intent);
    }

    static void render(Context context) {
        renderLocale(context);
        // A refresh also updates any selector currently showing Copilot.
        QuotaWidget.render(context);
    }

    static void renderLocale(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, CopilotWidget.class));
        CopilotStore.Reading reading = CopilotStore.reading(context);
        for (int id : ids) {
            RemoteViews compact = card(context, id, true, reading);
            RemoteViews large = card(context, id, false, reading);
            Bundle options = manager.getAppWidgetOptions(id);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    && options.containsKey(AppWidgetManager.OPTION_APPWIDGET_SIZES)) {
                Map<SizeF, RemoteViews> sizes = new LinkedHashMap<>();
                sizes.put(COMPACT, compact);
                sizes.put(LARGE, large);
                manager.updateAppWidget(id, new RemoteViews(sizes));
            } else {
                boolean fits = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) >= LARGE.getWidth()
                        && options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) >= LARGE.getHeight();
                manager.updateAppWidget(id, fits ? large : compact);
            }
        }
    }

    static RemoteViews card(Context context, int id, boolean compact, CopilotStore.Reading reading) {
        RemoteViews view = AgentCard.renderCopilot(context, reading, compact);
        PendingIntent open = QuotaWidget.open(context, id);
        PendingIntent refresh = PendingIntent.getBroadcast(context, id,
                new Intent(context, CopilotWidget.class).setAction(REFRESH), FLAGS);
        view.setOnClickPendingIntent(R.id.widget_root, open);
        view.setOnClickPendingIntent(R.id.provider_selector, open);
        view.setOnClickPendingIntent(R.id.refresh, reading.configured ? refresh : open);
        return view;
    }
}
