package fr.widget.quotas;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class QuotaWidget extends AppWidgetProvider {
    private static final String REFRESH = "fr.widget.quotas.REFRESH";
    private static final int FLAGS = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
    private static final SizeF COMPACT_SIZE = new SizeF(210, 120);
    private static final SizeF LARGE_SIZE = new SizeF(240, 196);

    private static List<Class<? extends QuotaWidget>> providerTypes(Context context) {
        return multiProvider(context)
                ? Arrays.asList(QuotaWidget.class, Switcher.class, LockScreen.class)
                : Arrays.asList(QuotaWidget.class, LockScreen.class);
    }

    private static boolean multiProvider(Context context) {
        return context.getResources().getBoolean(R.bool.multi_provider_enabled);
    }

    public static final class Switcher extends QuotaWidget {}
    public static final class LockScreen extends QuotaWidget {}

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        render(context);
        if (hasCodexWidgets(context)) RefreshJob.request(context, false);
        if (hasCopilotSwitchers(context)) CopilotRefreshJob.request(context);
    }

    @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id,
                                                     Bundle options) {
        // LockStar contents scale in the host without regenerating the same two bitmaps.
        // On home, keep the legacy size-bucket callback but don't reschedule provider work.
        if (!(this instanceof LockScreen)) render(context, false);
    }

    @Override public void onDisabled(Context context) {
        render(context);
    }

    @Override public void onDeleted(Context context, int[] ids) {
        SharedPreferences.Editor editor = selections(context).edit();
        for (int id : ids) editor.remove(Integer.toString(id));
        editor.apply();
        render(context);
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (REFRESH.equals(intent.getAction())) {
            RefreshJob.request(context, true);
            return;
        }
        if (Intent.ACTION_LOCALE_CHANGED.equals(intent.getAction())) {
            // Re-render cached text only: changing language must never schedule a provider read.
            render(context, false);
            if (multiProvider(context)) CopilotWidget.renderLocale(context);
            DemoWidget.renderLocale(context);
            ResetNotifications.relocalize(context);
            ThresholdNotifications.relocalize(context);
            return;
        }
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            render(context);
            if (hasCodexWidgets(context)) RefreshJob.request(context, false);
            if (hasCopilotSwitchers(context)) CopilotRefreshJob.request(context);
            return;
        }
        super.onReceive(context, intent);
    }

    private static SharedPreferences selections(Context context) {
        return context.getSharedPreferences("widget_providers", Context.MODE_PRIVATE);
    }

    private static AgentProvider choice(Context context, int id) {
        String name = selections(context).getString(Integer.toString(id), AgentProvider.CODEX.name());
        try {
            return AgentProvider.valueOf(name);
        } catch (IllegalArgumentException e) {
            // Previous versions may have stored CLAUDE or another unsupported value.
            return AgentProvider.CODEX;
        }
    }

    static AgentProvider selected(Context context, int id) {
        AppWidgetProviderInfo info = AppWidgetManager.getInstance(context).getAppWidgetInfo(id);
        if (info == null) return null;
        if (multiProvider(context) && new ComponentName(context, Switcher.class).equals(info.provider)) {
            return choice(context, id);
        }
        if (new ComponentName(context, QuotaWidget.class).equals(info.provider)
                || new ComponentName(context, LockScreen.class).equals(info.provider)) return AgentProvider.CODEX;
        if (multiProvider(context) && new ComponentName(context, CopilotWidget.class).equals(info.provider)) {
            return AgentProvider.COPILOT;
        }
        return null;
    }

    static PendingIntent open(Context context, int id) {
        Intent launch = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        return PendingIntent.getActivity(context, id, launch, FLAGS);
    }

    private static PendingIntent reconnect(Context context, int id) {
        Intent launch = new Intent(context, CodexReconnectActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        return PendingIntent.getActivity(context, id, launch, FLAGS);
    }

    static boolean isSwitcher(Context context, int id) {
        if (!multiProvider(context)) return false;
        AppWidgetProviderInfo info = AppWidgetManager.getInstance(context).getAppWidgetInfo(id);
        return info != null && new ComponentName(context, Switcher.class).equals(info.provider);
    }

    static void select(Context context, int id, AgentProvider provider) {
        if (!isSwitcher(context, id)) return;
        selections(context).edit().putString(Integer.toString(id), provider.name()).apply();
        AppProviderSelection.remember(context, provider);
        render(context);
        if (provider == AgentProvider.CODEX) RefreshJob.request(context, false);
        else CopilotRefreshJob.request(context);
    }

    private static int[] ids(Context context, AppWidgetManager manager, Class<? extends QuotaWidget> type) {
        return manager.getAppWidgetIds(new ComponentName(context, type));
    }

    static boolean hasCodexWidgets(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (Class<? extends QuotaWidget> type : providerTypes(context)) {
            for (int id : ids(context, manager, type)) {
                if (type != Switcher.class || choice(context, id) == AgentProvider.CODEX) return true;
            }
        }
        return false;
    }

    static boolean hasCopilotSwitchers(Context context) {
        if (!multiProvider(context)) return false;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (int id : ids(context, manager, Switcher.class)) {
            if (choice(context, id) == AgentProvider.COPILOT) return true;
        }
        return false;
    }

    static void render(Context context) {
        render(context, true);
    }

    private static void render(Context context, boolean updateJobs) {
        QuotaState state = QuotaState.load(context);
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        boolean hasCodex = false;
        boolean hasCopilotSwitcher = false;
        CopilotStore.Reading copilot = multiProvider(context) ? CopilotStore.reading(context) : null;
        RemoteViews lockScreen = null;
        for (Class<? extends QuotaWidget> type : providerTypes(context)) {
            boolean switchable = type == Switcher.class;
            for (int id : ids(context, manager, type)) {
                AgentProvider provider = switchable ? choice(context, id) : AgentProvider.CODEX;
                hasCodex |= provider == AgentProvider.CODEX;
                hasCopilotSwitcher |= provider == AgentProvider.COPILOT;
                if (type == LockScreen.class) {
                    if (lockScreen == null) lockScreen = CodexLockScreenCard.render(context, state);
                    manager.updateAppWidget(id, lockScreen);
                } else {
                    update(context, manager, state, copilot, id, provider, switchable);
                }
            }
        }
        if (!updateJobs) return;
        RefreshJob.updatePeriodic(context, state.canRefresh() && hasCodex);
        boolean hasDedicatedCopilot = copilot != null
                && manager.getAppWidgetIds(new ComponentName(context, CopilotWidget.class)).length > 0;
        CopilotRefreshJob.updatePeriodic(context,
                copilot != null && copilot.configured && (hasDedicatedCopilot || hasCopilotSwitcher));
    }

    private static void update(Context context, AppWidgetManager manager, QuotaState state,
                               CopilotStore.Reading copilot, int id, AgentProvider provider, boolean switchable) {
        RemoteViews compact = card(context, state, copilot, id, true, provider, switchable);
        RemoteViews large = card(context, state, copilot, id, false, provider, switchable);
        Bundle options = manager.getAppWidgetOptions(id);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && options.containsKey(AppWidgetManager.OPTION_APPWIDGET_SIZES)) {
            Map<SizeF, RemoteViews> sizes = new LinkedHashMap<>();
            sizes.put(COMPACT_SIZE, compact);
            sizes.put(LARGE_SIZE, large);
            manager.updateAppWidget(id, new RemoteViews(sizes));
        } else {
            boolean fits = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) >= LARGE_SIZE.getWidth()
                    && options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) >= LARGE_SIZE.getHeight();
            manager.updateAppWidget(id, fits ? large : compact);
        }
    }

    private static RemoteViews card(Context context, QuotaState state, CopilotStore.Reading copilot,
                                    int id, boolean compact, AgentProvider provider, boolean switchable) {
        RemoteViews view;
        if (provider == AgentProvider.COPILOT) {
            view = CopilotWidget.card(context, id, compact, copilot);
        } else {
            int layout = compact ? R.layout.quota_widget_compact : R.layout.quota_widget;
            view = AgentCard.render(context,
                    QuotaCards.forProvider(AgentProvider.CODEX, state, RefreshJob.refreshing),
                    layout, AgentProvider.CODEX);
            PendingIntent open = state.reconnectRequired ? reconnect(context, id) : open(context, id);
            PendingIntent refresh = PendingIntent.getBroadcast(context, id,
                    new Intent(context, QuotaWidget.class).setAction(REFRESH), FLAGS);
            view.setOnClickPendingIntent(R.id.widget_root, open);
            view.setViewVisibility(R.id.widget_brand, View.VISIBLE);
            view.setOnClickPendingIntent(R.id.refresh, state.canRefresh() ? refresh : open);
            view.setViewVisibility(R.id.provider_chevron, View.GONE);
            view.setContentDescription(R.id.provider_selector, context.getString(provider.name));
            view.setOnClickPendingIntent(R.id.provider_selector, open);
        }
        if (switchable) {
            PendingIntent picker = PendingIntent.getActivity(context, id,
                    new Intent(context, WidgetProviderPicker.class)
                            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id), FLAGS);
            view.setViewVisibility(R.id.provider_chevron, View.VISIBLE);
            view.setContentDescription(R.id.provider_selector,
                    context.getString(R.string.switch_provider_accessibility, context.getString(provider.name)));
            view.setOnClickPendingIntent(R.id.provider_selector, picker);
        }
        return view;
    }
}
