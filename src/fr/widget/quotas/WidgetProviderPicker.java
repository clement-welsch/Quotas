package fr.widget.quotas;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.os.Bundle;

public final class WidgetProviderPicker extends Activity {
    private AlertDialog picker;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID);
        if (!QuotaWidget.isSwitcher(this, id)) {
            finish();
            return;
        }
        AgentProvider[] providers = AgentProvider.values();
        if (providers.length < 2) {
            finish();
            return;
        }
        AgentProvider current = QuotaWidget.selected(this, id);
        if (current == null) {
            finish();
            return;
        }
        String[] names = new String[providers.length];
        for (int i = 0; i < providers.length; i++) {
            names[i] = getString(providers[i].name);
        }
        picker = new AlertDialog.Builder(this).setTitle(R.string.choose_provider)
                .setSingleChoiceItems(names, current.ordinal(), (dialog, index) -> {
                    QuotaWidget.select(this, id, providers[index]);
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.widget_dialog_cancel, null)
                .create();
        picker.setOnDismissListener(dialog -> finish());
        picker.show();
    }

    @Override protected void onDestroy() {
        if (picker != null) {
            picker.setOnDismissListener(null);
            picker.dismiss();
        }
        super.onDestroy();
    }
}
