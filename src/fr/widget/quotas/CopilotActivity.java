package fr.widget.quotas;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RemoteViews;
import android.widget.ScrollView;
import android.widget.TextView;

public final class CopilotActivity extends Activity {
    private LinearLayout card;
    private LinearLayout actions;
    private TextView status;
    private Typeface inter;
    private SharedPreferences prefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (store, key) -> show();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        inter = getResources().getFont(R.font.inter);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.background));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = getResources().getDimensionPixelSize(R.dimen.space_lg);
        page.setPadding(pad, pad, pad, pad);
        scroll.setOnApplyWindowInsetsListener((view, inset) -> {
            page.setPadding(pad, pad + inset.getSystemWindowInsetTop(), pad, pad + inset.getSystemWindowInsetBottom());
            return inset;
        });
        scroll.addView(page);
        TextView title = label(R.string.copilot_beta, 22);
        title.setAccessibilityHeading(true);
        page.addView(title);
        page.addView(label(R.string.copilot_help, 14));
        card = new LinearLayout(this);
        page.addView(card, new LinearLayout.LayoutParams(-1, -2));
        actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        page.addView(actions);
        status = label(0, 14);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        page.addView(status);
        setContentView(scroll);
        prefs = CopilotStore.prefs(this);
        prefs.registerOnSharedPreferenceChangeListener(listener);
        show();
    }

    @Override public void onResume() {
        super.onResume();
        if (card != null) show();
    }

    private TextView label(int text, int sp) {
        TextView v = new TextView(this);
        if (text != 0) v.setText(text);
        v.setTextSize(sp);
        v.setTextColor(getColor(R.color.text_primary));
        v.setTypeface(inter);
        return v;
    }

    private void show() {
        CopilotStore.Reading reading = CopilotStore.reading(this);
        RemoteViews remote = AgentCard.renderCopilot(this, reading, false);
        View preview = remote.apply(this, card);
        preview.findViewById(R.id.refresh).setOnClickListener(v -> {
            if (reading.configured) request();
            else connect();
        });
        card.removeAllViews();
        card.addView(preview, new LinearLayout.LayoutParams(-1, -2));
        actions.removeAllViews();
        if (reading.configured) {
            button(R.string.copilot_refresh, QuotasActionButton.Kind.PRIMARY, this::request);
            button(R.string.copilot_disconnect, QuotasActionButton.Kind.QUIET, () -> {
                CopilotRefreshJob.disconnect(this);
                status.setText("");
                show();
            });
        } else {
            button(R.string.copilot_connect, QuotasActionButton.Kind.PRIMARY, this::connect);
        }
        button(R.string.copilot_pin, QuotasActionButton.Kind.SECONDARY, this::pin);
    }

    private void button(int label, QuotasActionButton.Kind kind, Runnable onClick) {
        Button button = new Button(this, null, 0);
        button.setText(label);
        QuotasActionButton.style(button, inter, kind);
        button.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = getResources().getDimensionPixelSize(R.dimen.space_sm);
        actions.addView(button, params);
    }

    private void connect() {
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        int pad = getResources().getDimensionPixelSize(R.dimen.space_lg);
        fields.setPadding(pad, 0, pad, 0);
        EditText login = new EditText(this);
        login.setSingleLine(true);
        login.setHint(R.string.copilot_login);
        login.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        login.setSaveEnabled(false);
        fields.addView(login);
        EditText token = new EditText(this);
        token.setSingleLine(true);
        token.setHint(R.string.copilot_token);
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        token.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        token.setSaveEnabled(false);
        fields.addView(token);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.copilot_connect)
                .setMessage(R.string.copilot_token_help).setView(fields)
                .setPositiveButton(android.R.string.ok, null).setNegativeButton(android.R.string.cancel, null).create();
        dialog.setOnDismissListener(ignored -> token.setText(""));
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        QuotasActionButton.style(dialog.getButton(AlertDialog.BUTTON_POSITIVE),
                inter, QuotasActionButton.Kind.PRIMARY);
        QuotasActionButton.style(dialog.getButton(AlertDialog.BUTTON_NEGATIVE),
                inter, QuotasActionButton.Kind.SECONDARY);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = login.getText().toString().trim();
            String secret = token.getText().toString().trim();
            if (!CopilotSource.validLogin(name)) { login.setError(getString(R.string.copilot_login_error)); return; }
            if (!CopilotSource.validToken(secret)) { token.setError(getString(R.string.copilot_token_error)); return; }
            try {
                CopilotStore.connect(this, name, secret);
            } catch (Exception e) {
                token.setError(getString(R.string.copilot_storage_error));
                return;
            }
            dialog.dismiss();
            CopilotWidget.render(this);
            request();
            show();
        });
    }

    private void request() {
        status.setText(CopilotRefreshJob.request(this) ? R.string.refresh_requested : R.string.copilot_failed);
    }

    private void pin() {
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        if (!manager.isRequestPinAppWidgetSupported() ||
                !manager.requestPinAppWidget(new ComponentName(this, CopilotWidget.class), null, null)) {
            status.setText(R.string.pin_widget_help);
        }
    }

    @Override public void onDestroy() {
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(listener);
        super.onDestroy();
    }
}
