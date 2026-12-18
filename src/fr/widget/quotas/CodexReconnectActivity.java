package fr.widget.quotas;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;

/** Only the existing Codex widget's immutable PendingIntent can open this route externally. */
public final class CodexReconnectActivity extends MainActivity {
    private boolean handled;

    @Override public void onCreate(Bundle state) {
        handled = state != null;
        super.onCreate(state);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handled = false;
    }

    @Override public void onResume() {
        Intent intent = getIntent();
        int id = intent == null ? AppWidgetManager.INVALID_APPWIDGET_ID
                : intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        super.onResume();
        if (handled) return;
        handled = true;
        if (QuotaWidget.selected(this, id) == AgentProvider.CODEX) reconnectFromCodexWidget();
    }
}
