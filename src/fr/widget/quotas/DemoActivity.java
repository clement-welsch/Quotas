package fr.widget.quotas;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public final class DemoActivity extends Activity {
    static final String DEMO = "quotas_demo";
    static final String DEMO_NOW = "quotas_demo_now";
    private long demoNow;
    private LinearLayout page;
    private Typeface inter;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        inter = getResources().getFont(R.font.inter);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.background));
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int inset = getResources().getDimensionPixelSize(R.dimen.space_lg);
        page.setPadding(inset, inset, inset, inset);
        scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            page.setPadding(inset, inset + insets.getSystemWindowInsetTop(),
                    inset, inset + insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(scroll);
        TextView title = new TextView(this);
        title.setText(R.string.demo_disclaimer);
        title.setTextColor(getColor(R.color.text_primary));
        title.setTextSize(20);
        title.setTypeface(inter, Typeface.BOLD);
        title.setAccessibilityHeading(true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.bottomMargin = getResources().getDimensionPixelSize(R.dimen.space_md);
        page.addView(title, titleParams);
        demoNow = state == null ? System.currentTimeMillis() : state.getLong(DEMO_NOW);
        page.addView(DemoWidget.card(this, false, demoNow).apply(this, page),
                new LinearLayout.LayoutParams(-1, -2));
        action(R.string.demo_history, QuotasActionButton.Kind.PRIMARY, () ->
                startActivity(new Intent(this, QuotaHistoryActivity.class).putExtra(DEMO, true).putExtra(DEMO_NOW, demoNow)));
        action(R.string.demo_pin, QuotasActionButton.Kind.SECONDARY, this::pin);
        action(R.string.demo_exit, QuotasActionButton.Kind.QUIET, this::exitDemo);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong(DEMO_NOW, demoNow);
    }

    private void exitDemo() {
        // The home app and widget can each have opened their own demo screen.
        Intent home = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(home);
        finish();
    }

    private void action(int label, QuotasActionButton.Kind kind, Runnable click) {
        Button button = new Button(this);
        button.setText(label);
        QuotasActionButton.style(button, inter, kind);
        button.setMinHeight(Math.round(48 * getResources().getDisplayMetrics().density));
        button.setOnClickListener(v -> click.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = getResources().getDimensionPixelSize(R.dimen.space_sm);
        page.addView(button, params);
    }

    private void pin() {
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        if (!manager.isRequestPinAppWidgetSupported()
                || !manager.requestPinAppWidget(new ComponentName(this, DemoWidget.class), null, null)) {
            Toast.makeText(this, R.string.demo_pin_help, Toast.LENGTH_LONG).show();
        }
    }
}
