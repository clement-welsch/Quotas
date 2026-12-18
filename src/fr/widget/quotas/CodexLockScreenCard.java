package fr.widget.quotas;

import android.content.Context;
import android.app.WallpaperManager;
import android.app.WallpaperColors;
import android.graphics.Color;
import android.os.Build;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import android.widget.RemoteViews;

final class CodexLockScreenCard {
    private static final int ART_SIZE = 156;
    private static final int BITMAP_SIZE = 216;
    private static final RectF ARC = new RectF(10, 10, ART_SIZE - 10, ART_SIZE - 10);

    private CodexLockScreenCard() {}

    static RemoteViews render(Context context, QuotaState state) {
        CodexQuickReading reading = CodexQuickReading.from(
                state.snapshot(false), System.currentTimeMillis());
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.codex_lock_widget);
        int accent = adaptiveAccent(context);
        int textColor = WidgetGaugeContrast.fill(accent);
        views.setTextColor(R.id.codex_lock_five_label, textColor);
        views.setTextColor(R.id.codex_lock_week_label, textColor);
        views.setTextColor(R.id.codex_lock_five_value, textColor);
        views.setTextColor(R.id.codex_lock_week_value, textColor);
        views.setTextColor(R.id.codex_lock_status, textColor);
        update(context, views, R.id.codex_lock_five_group, R.id.codex_lock_five_ring,
                R.id.codex_lock_five_value, R.string.five_hours, reading.fiveHourPercent, accent);
        update(context, views, R.id.codex_lock_week_group, R.id.codex_lock_week_ring,
                R.id.codex_lock_week_value, R.string.weekly, reading.weeklyPercent, accent);

        int status = 0;
        switch (reading.status) {
            case CACHED: status = R.string.codex_lock_cached; break;
            case NO_READING: status = R.string.codex_lock_no_reading; break;
            case DISCONNECTED:
                status = state.reconnectRequired ? R.string.codex_reconnect_required
                        : R.string.codex_lock_disconnected;
                break;
            default: break;
        }
        views.setViewVisibility(R.id.codex_lock_status, status == 0 ? View.GONE : View.VISIBLE);
        views.setTextViewText(R.id.codex_lock_status, status == 0 ? "" : context.getString(status));
        return views;
    }

    private static void update(Context context, RemoteViews views, int group, int ring,
                               int value, int label, Integer percent, int accent) {
        String amount = percent == null ? context.getString(R.string.dash)
                : context.getString(R.string.codex_quick_percent, percent);
        String period = context.getString(label);
        views.setImageViewBitmap(ring, bitmap(context, percent, accent,
                context.getString(label == R.string.five_hours
                        ? R.string.codex_lock_five : R.string.codex_lock_week), amount));
        views.setViewVisibility(value, View.GONE);
        views.setViewVisibility(label == R.string.five_hours
                ? R.id.codex_lock_five_label : R.id.codex_lock_week_label, View.GONE);
        views.setContentDescription(group, percent == null
                ? context.getString(R.string.codex_lock_missing_accessibility, period)
                : context.getString(R.string.codex_lock_reading_accessibility, period, amount));
    }

    private static int adaptiveAccent(Context context) {
        try {
            WallpaperColors colors = WallpaperManager.getInstance(context)
                    .getWallpaperColors(WallpaperManager.FLAG_LOCK);
            if (colors != null) {
                Color candidate = colors.getSecondaryColor();
                if (candidate == null) candidate = colors.getPrimaryColor();
                return candidate.toArgb();
            }
        } catch (RuntimeException ignored) {
            // OEM or platform restrictions: use public system palette instead.
        }
        if (Build.VERSION.SDK_INT >= 31) {
            return context.getColor(android.R.color.system_accent1_200);
        }
        return context.getColor(R.color.accent);
    }

    private static Bitmap bitmap(Context context, Integer percent, int accent,
                                 String label, String amount) {
        Bitmap image = Bitmap.createBitmap(BITMAP_SIZE, BITMAP_SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        float resolution = BITMAP_SIZE / (float) ART_SIZE;
        canvas.scale(resolution, resolution);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        int fill = WidgetGaugeContrast.fill(accent);
        Shader gradient = new LinearGradient(0, 10, 0, ART_SIZE - 10,
                WidgetGaugeContrast.highlight(accent), fill, Shader.TileMode.CLAMP);

        // Dark keyline and light detail make the transparent track legible on either wallpaper.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(8);
        paint.setColor(WidgetGaugeContrast.EDGE);
        canvas.drawOval(ARC, paint);
        paint.setStrokeWidth(3.2f);
        paint.setColor(fill);
        paint.setAlpha(percent == null ? 160 : 195);
        canvas.drawOval(ARC, paint);
        paint.setAlpha(255);
        if (percent != null && percent > 0) {
            float sweep = 3.6f * Math.min(100, percent);
            paint.setStrokeWidth(14);
            paint.setColor(WidgetGaugeContrast.EDGE);
            canvas.drawArc(ARC, -90, sweep, false, paint);
            paint.setStrokeWidth(8.5f);
            paint.setShader(gradient);
            canvas.drawArc(ARC, -90, sweep, false, paint);
            paint.setShader(null);
        } else if (percent != null) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(WidgetGaugeContrast.EDGE);
            canvas.drawCircle(ART_SIZE / 2f, ARC.top, 6, paint);
            paint.setColor(context.getColor(R.color.quota_depleted));
            canvas.drawCircle(ART_SIZE / 2f, ARC.top, 3.8f, paint);
        }
        paint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        paint.setTextAlign(Paint.Align.CENTER);
        drawTallText(canvas, paint, gradient, label, 66, 34, 0.76f);
        drawTallText(canvas, paint, gradient,
                amount.replace(" ", "").replace("\u00a0", "").replace("\u202f", ""), 110, 46, 0.76f);
        return image;
    }

    private static void drawTallText(Canvas canvas, Paint paint, Shader fill, String text,
                                     float baseline, float size, float scaleX) {
        paint.setTextSize(size);
        paint.setTextScaleX(scaleX);
        float width = paint.measureText(text);
        if (width > 105) paint.setTextScaleX(scaleX * 105 / width);
        // Outline glyphs, not the widget: both the ring interior and the background stay clear.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(5);
        paint.setColor(WidgetGaugeContrast.EDGE);
        canvas.drawText(text, ART_SIZE / 2f, baseline, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(fill);
        canvas.drawText(text, ART_SIZE / 2f, baseline, paint);
        paint.setShader(null);
    }
}
