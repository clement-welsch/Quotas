package fr.widget.quotas;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class WhatsNewDialog {
    private static final String PREFERENCES = "whats_new";
    // The draft's old seen_revision also counted manual previews. Only count real acknowledgements.
    private static final String SEEN = "acknowledged_revision";

    private WhatsNewDialog() {}

    static Dialog offer(Activity host, boolean launcherEntry, boolean overlayBusy) {
        if (!launcherEntry || host.isFinishing() || host.isDestroyed()) return null;
        try {
            PackageInfo app = host.getPackageManager().getPackageInfo(host.getPackageName(), 0);
            SharedPreferences prefs = preferences(host);
            WhatsNewPolicy.Decision decision = WhatsNewPolicy.decide(launcherEntry, overlayBusy,
                    app.firstInstallTime, app.lastUpdateTime, prefs.getInt(SEEN, 0));
            if (decision == WhatsNewPolicy.Decision.SHOW) return show(host, () -> markSeen(prefs));
            if (decision == WhatsNewPolicy.Decision.BASELINE) markSeen(prefs);
        } catch (PackageManager.NameNotFoundException ignored) {
            // Missing package metadata should never prevent access to the main screen.
        }
        return null;
    }

    static Dialog show(Activity host) {
        return show(host, () -> {});
    }

    private static Dialog show(Activity host, Runnable acknowledge) {
        Typeface inter = host.getResources().getFont(R.font.inter);
        Dialog dialog = new Dialog(host);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnCancelListener(ignored -> acknowledge.run());

        int inset = space(host, R.dimen.space_xl);
        ScrollView scroll = new ScrollView(host);
        scroll.setBackground(shape(host, R.color.surface));
        scroll.setClipToOutline(true);
        LinearLayout page = new LinearLayout(host);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(inset, inset, inset, inset);
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));

        TextView title = label(host, inter, R.string.whats_new_title, R.dimen.text_app_title, true);
        scroll.setAccessibilityPaneTitle(host.getString(R.string.whats_new_title));
        title.setAccessibilityHeading(true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.bottomMargin = space(host, R.dimen.space_lg);
        page.addView(title, titleParams);

        card(host, page, inter, R.drawable.whats_new_dashboard, R.string.whats_new_dashboard_title,
                R.string.whats_new_dashboard_body);
        card(host, page, inter, R.drawable.whats_new_demo, R.string.whats_new_demo_title,
                R.string.whats_new_demo_body);

        Button done = new Button(host, null, 0);
        done.setText(R.string.whats_new_done);
        QuotasActionButton.style(done, inter, QuotasActionButton.Kind.PRIMARY);
        done.setMinHeight(dp(host, 48));
        done.setOnClickListener(v -> {
            acknowledge.run();
            dialog.dismiss();
        });
        LinearLayout.LayoutParams action = new LinearLayout.LayoutParams(-1, -2);
        action.topMargin = space(host, R.dimen.space_sm);
        page.addView(done, action);

        dialog.setContentView(scroll);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(0.55f);
        dialog.show();
        int screenWidth = dp(host, host.getResources().getConfiguration().screenWidthDp);
        int availableWidth = Math.max(dp(host, 1), screenWidth - 2 * space(host, R.dimen.space_lg));
        window.setLayout(Math.min(dp(host, 480), availableWidth), -2);
        return dialog;
    }

    private static void card(Activity host, LinearLayout page, Typeface inter, int drawing,
            int title, int body) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = space(host, R.dimen.space_md);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(shape(host, R.color.surface_elevated));
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.bottomMargin = space(host, R.dimen.space_md);
        page.addView(card, cardParams);

        ImageView image = new ImageView(host);
        image.setImageResource(drawing);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(image, new LinearLayout.LayoutParams(-1, dp(host, 80)));

        TextView heading = label(host, inter, title, R.dimen.text_agent_name_compact, true);
        heading.setAccessibilityHeading(true);
        card.addView(heading);

        TextView copy = label(host, inter, body, R.dimen.text_quota_label, false);
        copy.setPadding(0, space(host, R.dimen.space_xs), 0, 0);
        card.addView(copy);
    }

    private static TextView label(Activity host, Typeface inter, int text, int size, boolean heading) {
        TextView label = new TextView(host);
        label.setText(text);
        label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, host.getResources().getDimension(size));
        label.setTextColor(host.getColor(heading ? R.color.text_primary : R.color.text_secondary));
        label.setTypeface(inter, heading ? Typeface.BOLD : Typeface.NORMAL);
        return label;
    }

    private static GradientDrawable shape(Activity host, int color) {
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(host.getColor(color));
        surface.setCornerRadius(host.getResources().getDimension(R.dimen.card_radius));
        surface.setStroke(space(host, R.dimen.border_width), host.getColor(R.color.border));
        return surface;
    }

    private static SharedPreferences preferences(Activity host) {
        return host.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    private static void markSeen(SharedPreferences preferences) {
        int previous = preferences.getInt(SEEN, 0);
        if (previous < WhatsNewPolicy.CONTENT_REVISION) {
            preferences.edit().putInt(SEEN, WhatsNewPolicy.CONTENT_REVISION).apply();
        }
    }

    private static int space(Activity host, int resource) {
        return host.getResources().getDimensionPixelSize(resource);
    }

    private static int dp(Activity host, int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }
}
