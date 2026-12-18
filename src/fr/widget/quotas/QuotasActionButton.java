package fr.widget.quotas;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;

/** Visual variants for app actions. Keeps the Android Button semantics and keyboard behavior. */
final class QuotasActionButton {
    enum Kind { PRIMARY, WARNING_PRIMARY, SECONDARY, QUIET }

    private static final int[] DISABLED = {-android.R.attr.state_enabled};
    private static final int[] FOCUSED = {android.R.attr.state_focused};
    private static final int[] SELECTED = {android.R.attr.state_selected};
    private static final int[] SELECTED_FOCUSED = {android.R.attr.state_selected, android.R.attr.state_focused};
    private static final int[] DEFAULT = {};

    private QuotasActionButton() {}

    static void style(Button button, Typeface inter, Kind kind) {
        Context context = button.getContext();
        int background = context.getColor(R.color.background);
        int surface = context.getColor(R.color.surface_elevated);
        int accent = context.getColor(R.color.accent);
        int secondary = context.getColor(R.color.text_secondary);
        int outline = secondary;
        int text = context.getColor(R.color.text_primary);
        boolean solid = kind == Kind.PRIMARY || kind == Kind.WARNING_PRIMARY;
        int primaryFill = kind == Kind.WARNING_PRIMARY ? context.getColor(R.color.quota_attention) : accent;
        int fill = solid ? primaryFill : kind == Kind.SECONDARY ? surface : Color.TRANSPARENT;
        int border = solid ? primaryFill : kind == Kind.SECONDARY ? outline : Color.TRANSPARENT;
        int foreground = solid ? background : kind == Kind.SECONDARY ? text : secondary;

        StateListDrawable content = new StateListDrawable();
        content.addState(DISABLED, shape(context, surface, Color.TRANSPARENT, false));
        content.addState(FOCUSED, shape(context, fill, solid ? background : accent, true));
        content.addState(DEFAULT, shape(context, fill, border, false));
        int ripple = 0x33000000 | ((solid ? background : accent) & 0x00FFFFFF);

        button.setStateListAnimator(null);
        button.setElevation(0f);
        button.setBackgroundTintList(null);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), content,
                shape(context, Color.WHITE, Color.TRANSPARENT, false)));
        button.setTextColor(new ColorStateList(new int[][]{DISABLED, DEFAULT},
                new int[]{secondary, foreground}));
        button.setAllCaps(false);
        button.setTypeface(Typeface.create(inter, 600, false));
        button.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                context.getResources().getDimension(R.dimen.text_quota_label));
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(false);
        button.setMinHeight(context.getResources().getDimensionPixelSize(R.dimen.refresh_target));
        int horizontal = context.getResources().getDimensionPixelSize(R.dimen.space_lg);
        int vertical = context.getResources().getDimensionPixelSize(R.dimen.space_md);
        button.setPaddingRelative(horizontal, vertical, horizontal, vertical);
        button.setFocusable(true);
    }

    /**
     * History tabs switch only their selected state, so a quota refresh never replaces
     * the drawable during a touch/focus transition.
     */
    static void styleHistorySegment(Button button, Typeface inter) {
        style(button, inter, Kind.SECONDARY);
        Context context = button.getContext();
        int accent = context.getColor(R.color.accent);
        int activeSurface = (accent & 0x00FFFFFF) | 0x45000000;
        int muted = context.getColor(R.color.text_secondary);
        int text = context.getColor(R.color.text_primary);

        StateListDrawable content = new StateListDrawable();
        content.addState(SELECTED_FOCUSED, segmentFill(context, activeSurface, accent));
        content.addState(SELECTED, segmentFill(context, activeSurface, Color.TRANSPARENT));
        content.addState(FOCUSED, segmentFill(context, Color.TRANSPARENT, accent));
        content.addState(DEFAULT, segmentFill(context, Color.TRANSPARENT, Color.TRANSPARENT));
        button.setBackgroundTintList(null);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x20FFFFFF), content,
                segmentFill(context, Color.WHITE, Color.TRANSPARENT)));
        button.setTextColor(new ColorStateList(new int[][]{DISABLED, SELECTED, DEFAULT},
                new int[]{muted, text, muted}));
        button.setTextSize(13);
        float density = context.getResources().getDisplayMetrics().density;
        int inset = Math.round(11 * density);
        button.setPaddingRelative(inset, 0, inset, 0);
        button.setMinWidth(context.getResources().getDimensionPixelSize(R.dimen.refresh_target));
        if (android.os.Build.VERSION.SDK_INT >= 29) button.setForceDarkAllowed(false);
        button.refreshDrawableState();
    }

    private static GradientDrawable segmentFill(Context context, int fill, int focusBorder) {
        GradientDrawable rectangle = new GradientDrawable();
        rectangle.setColor(fill);
        if (focusBorder != Color.TRANSPARENT) {
            rectangle.setStroke(2 * context.getResources().getDimensionPixelSize(R.dimen.border_width), focusBorder);
        }
        // No corner radius here: the parent rail clips both fill and ripple to one outline.
        return rectangle;
    }

    private static GradientDrawable shape(Context context, int fill, int border, boolean focused) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(context.getResources().getDimension(R.dimen.card_radius));
        if (border != Color.TRANSPARENT) {
            int stroke = context.getResources().getDimensionPixelSize(R.dimen.border_width);
            shape.setStroke(focused ? 2 * stroke : stroke, border);
        }
        return shape;
    }
}
