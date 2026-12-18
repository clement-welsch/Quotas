package fr.widget.quotas;

import android.content.Context;
import android.content.SharedPreferences;

final class AppProviderSelection {
    private static final String LAST = "last_provider";
    private AppProviderSelection() {}

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("app_provider_navigation", Context.MODE_PRIVATE);
    }

    static String last(Context context) {
        return preferences(context).getString(LAST, null);
    }

    static void remember(Context context, AgentProvider provider) {
        preferences(context).edit().putString(LAST, provider.name()).apply();
    }
}
