package fr.widget.quotas;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

final class WindowThresholdDialog {
    private WindowThresholdDialog() {}

    static Dialog show(Activity activity, Typeface typeface) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        int inset = space(activity, R.dimen.space_lg);
        ScrollView scroll = new ScrollView(activity);
        scroll.setBackground(shape(activity, R.color.surface));
        scroll.setClipToOutline(true);
        scroll.setAccessibilityPaneTitle(activity.getString(R.string.settings_window_thresholds));

        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(inset, inset, inset, inset);
        scroll.addView(form, new ScrollView.LayoutParams(-1, -2));

        TextView title = new TextView(activity);
        title.setText(R.string.settings_window_thresholds);
        styleLabel(title, typeface, R.dimen.text_app_title, R.color.text_primary, 700);
        title.setAccessibilityHeading(true);
        form.addView(title);

        LinearLayout modeCard = card(activity, form);
        CheckBox shared = new CheckBox(activity);
        shared.setText(R.string.settings_window_threshold_use_shared);
        styleLabel(shared, typeface, R.dimen.text_quota_label, R.color.text_primary, 600);
        shared.setMinHeight(space(activity, R.dimen.refresh_target));
        int accent = activity.getColor(R.color.accent);
        int secondary = activity.getColor(R.color.text_secondary);
        shared.setButtonTintList(new ColorStateList(
                new int[][] {{android.R.attr.state_checked}, {}}, new int[] {accent, secondary}));
        shared.setChecked(!CodexThresholdPreference.independent(activity));
        modeCard.addView(shared, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout sharedGroup = group(activity, form);
        SeekBar common = slider(activity, sharedGroup, typeface, R.string.settings_window_shared,
                CodexThresholdPreference.shared(activity));
        LinearLayout separateGroup = group(activity, form);
        SeekBar five = slider(activity, separateGroup, typeface, R.string.settings_window_five,
                CodexThresholdPreference.separate(activity, QuotaThreshold.FIVE_HOUR_MINUTES));
        SeekBar week = slider(activity, separateGroup, typeface, R.string.settings_window_week,
                CodexThresholdPreference.separate(activity, QuotaThreshold.WEEK_MINUTES));
        showMode(shared.isChecked(), sharedGroup, separateGroup);
        shared.setOnCheckedChangeListener((button, checked) -> showMode(checked, sharedGroup, separateGroup));

        TextView note = new TextView(activity);
        note.setText(R.string.settings_window_threshold_note);
        styleLabel(note, typeface, R.dimen.text_quota_label, R.color.text_secondary, 400);
        form.addView(note, spaced(activity, R.dimen.space_md));

        Button save = action(activity, typeface, R.string.settings_window_threshold_save, QuotasActionButton.Kind.PRIMARY);
        save.setOnClickListener(v -> {
            CodexThresholdPreference.saveSettings(activity, !shared.isChecked(),
                    common.getProgress(), five.getProgress(), week.getProgress());
            dialog.dismiss();
        });
        form.addView(save, spaced(activity, R.dimen.space_lg));
        Button cancel = action(activity, typeface, R.string.history_cancel, QuotasActionButton.Kind.SECONDARY);
        cancel.setOnClickListener(v -> dialog.cancel());
        form.addView(cancel, spaced(activity, R.dimen.space_sm));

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

    private static Button action(Activity activity, Typeface typeface, int text, QuotasActionButton.Kind kind) {
        Button button = new Button(activity, null, 0);
        button.setText(text);
        QuotasActionButton.style(button, typeface, kind);
        return button;
    }

    private static LinearLayout card(Activity activity, LinearLayout parent) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = space(activity, R.dimen.space_md);
        card.setPaddingRelative(pad, pad, pad, pad);
        card.setBackground(shape(activity, R.color.surface_elevated));
        parent.addView(card, spaced(activity, R.dimen.space_sm));
        return card;
    }

    private static LinearLayout.LayoutParams spaced(Activity activity, int token) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = space(activity, token);
        return params;
    }

    private static GradientDrawable shape(Activity activity, int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(activity.getColor(color));
        shape.setCornerRadius(activity.getResources().getDimension(R.dimen.card_radius));
        shape.setStroke(space(activity, R.dimen.border_width), activity.getColor(R.color.border));
        return shape;
    }

    private static void styleLabel(TextView view, Typeface typeface, int size, int color, int weight) {
        view.setTextColor(view.getContext().getColor(color));
        view.setTypeface(Typeface.create(typeface, weight, false));
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, view.getResources().getDimension(size));
    }

    private static int space(Activity activity, int token) {
        return activity.getResources().getDimensionPixelSize(token);
    }

    private static LinearLayout group(Activity activity, LinearLayout parent) {
        LinearLayout group = new LinearLayout(activity);
        group.setOrientation(LinearLayout.VERTICAL);
        parent.addView(group, new LinearLayout.LayoutParams(-1, -2));
        return group;
    }

    private static void showMode(boolean shared, View common, View separate) {
        common.setVisibility(shared ? View.VISIBLE : View.GONE);
        separate.setVisibility(shared ? View.GONE : View.VISIBLE);
    }

    private static SeekBar slider(Activity activity, LinearLayout parent, Typeface typeface, int title, int progress) {
        LinearLayout form = card(activity, parent);
        TextView label = new TextView(activity);
        styleLabel(label, typeface, R.dimen.text_quota_label, R.color.text_primary, 600);
        label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        form.addView(label);
        SeekBar slider = new SeekBar(activity);
        slider.setContentDescription(activity.getString(title));
        slider.setMin(CodexThresholdPreference.MIN);
        slider.setMax(CodexThresholdPreference.MAX);
        slider.setProgress(progress);
        slider.setMinHeight(space(activity, R.dimen.refresh_target));
        ColorStateList accent = ColorStateList.valueOf(activity.getColor(R.color.accent));
        slider.setProgressTintList(accent);
        slider.setThumbTintList(accent);
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(activity.getColor(R.color.text_secondary)));
        label.setText(activity.getString(R.string.settings_window_threshold_value, activity.getString(title), slider.getProgress()));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                label.setText(activity.getString(R.string.settings_window_threshold_value, activity.getString(title), value));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        form.addView(slider, new LinearLayout.LayoutParams(-1, -2));
        return slider;
    }

    private static int dp(Activity activity, int dp) {
        return Math.round(dp * activity.getResources().getDisplayMetrics().density);
    }
}
