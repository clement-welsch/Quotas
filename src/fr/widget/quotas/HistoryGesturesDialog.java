package fr.widget.quotas;

import android.app.Activity;
import android.app.Dialog;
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

/** Shared by the first visit and the permanent Settings tutorial. */
final class HistoryGesturesDialog {
    private HistoryGesturesDialog() {}

    static Dialog show(Activity activity, Typeface inter) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(false);

        int inset = space(activity, R.dimen.space_lg);
        ScrollView scroll = new ScrollView(activity);
        scroll.setBackground(shape(activity, R.color.surface));
        scroll.setClipToOutline(true);
        scroll.setAccessibilityPaneTitle(activity.getString(R.string.history_gestures_intro_title));
        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(inset, inset, inset, inset);
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));

        TextView title = label(activity, inter, R.string.history_gestures_intro_title,
                R.dimen.text_app_title, true);
        title.setAccessibilityHeading(true);
        page.addView(title);
        gesture(activity, page, inter, R.drawable.history_gesture_zoom,
                R.string.history_gestures_zoom_title, R.string.history_gestures_zoom_body);
        gesture(activity, page, inter, R.drawable.history_gesture_pan,
                R.string.history_gestures_pan_title, R.string.history_gestures_pan_body);

        TextView tip = label(activity, inter, R.string.history_gestures_tip, R.dimen.text_quota_label, false);
        LinearLayout.LayoutParams spaced = new LinearLayout.LayoutParams(-1, -2);
        spaced.topMargin = space(activity, R.dimen.space_md);
        page.addView(tip, spaced);

        Button done = new Button(activity, null, 0);
        done.setText(R.string.history_gestures_intro_ok);
        QuotasActionButton.style(done, inter, QuotasActionButton.Kind.PRIMARY);
        done.setMinHeight(dp(activity, 48));
        done.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams action = new LinearLayout.LayoutParams(-1, -2);
        action.topMargin = space(activity, R.dimen.space_lg);
        page.addView(done, action);

        dialog.setContentView(scroll);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(0.55f);
        dialog.show();
        int screenWidth = dp(activity, activity.getResources().getConfiguration().screenWidthDp);
        window.setLayout(Math.min(dp(activity, 440), Math.max(1, screenWidth - 2 * inset)), -2);
        return dialog;
    }

    private static void gesture(Activity host, LinearLayout page, Typeface inter, int drawable,
            int title, int body) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        int padding = space(host, R.dimen.space_md);
        card.setPadding(padding, padding, padding, padding);
        card.setBackground(shape(host, R.color.surface_elevated));
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.topMargin = padding;
        page.addView(card, cardParams);

        ImageView image = new ImageView(host);
        image.setImageResource(drawable);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        // The text immediately below explains the same gesture for TalkBack.
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(image, new LinearLayout.LayoutParams(-1, dp(host, 60)));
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

    private static int space(Activity host, int resource) {
        return host.getResources().getDimensionPixelSize(resource);
    }

    private static int dp(Activity host, int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }
}
