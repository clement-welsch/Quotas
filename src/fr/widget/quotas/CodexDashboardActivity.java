package fr.widget.quotas;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class CodexDashboardActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable update = this::refresh;
    private SharedPreferences prefs;
    private Typeface inter;
    private TextView status, next, empty;
    private Button reload, alerts, fiveTab, weekTab;
    private Meter five, week;
    private Chart chart;
    private boolean wide;
    private int window = QuotaHistory.FIVE_HOURS;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (store, key) -> {
        if (QuotaState.HISTORY_UPDATED.equals(key) || QuotaState.affectsReading(key)) {
            handler.removeCallbacks(update);
            handler.post(update);
        }
    };

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(CodexScreenLocale.wrap(base));
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (saved != null && saved.getInt("window") == QuotaHistory.WEEKLY) window = QuotaHistory.WEEKLY;
        prefs = QuotaState.preferences(this);
        inter = getResources().getFont(R.font.inter);
        Configuration configuration = getResources().getConfiguration();
        wide = CodexDashboard.landscape(configuration.orientation == Configuration.ORIENTATION_LANDSCAPE,
                configuration.screenWidthDp, configuration.fontScale);
        boolean rings = CodexDashboard.circular(wide, configuration.screenWidthDp, configuration.fontScale);
        if (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE && !wide) rings = false;
        build(rings);
    }

    private void build(boolean rings) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(color(R.color.background));
        LinearLayout page = column();
        page.setPadding(dp(16), dp(6), dp(16), dp(8));
        scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                page.setPadding(dp(16) + bars.left, dp(6) + bars.top,
                        dp(16) + bars.right, dp(8) + bars.bottom);
            } else {
                page.setPadding(dp(16) + insets.getSystemWindowInsetLeft(),
                        dp(6) + insets.getSystemWindowInsetTop(),
                        dp(16) + insets.getSystemWindowInsetRight(),
                        dp(8) + insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        setContentView(scroll);

        LinearLayout header = row();
        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_history_back);
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setColorFilter(color(R.color.text_primary));
        android.util.TypedValue ripple = new android.util.TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)) {
            back.setBackgroundResource(ripple.resourceId);
        }
        back.setContentDescription(getString(R.string.history_back));
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = text(getString(R.string.dashboard_title), 23, true);
        title.setAccessibilityHeading(true);
        header.addView(title, stretch());
        status = text("", 12, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if (wide) {
            status.setPadding(dp(8), 0, dp(12), 0);
            header.addView(status);
        }
        reload = button(getString(R.string.dashboard_refresh), () -> RefreshJob.request(this, true));
        header.addView(reload);
        page.addView(header);
        if (!wide) {
            status.setPadding(dp(8), dp(3), dp(8), 0);
            page.addView(status);
        }

        LinearLayout groups = wide ? row() : column();
        groups.setGravity(Gravity.TOP);
        append(page, groups, 8);
        LinearLayout left = column();
        LinearLayout right = column();
        if (wide) {
            groups.addView(left, new LinearLayout.LayoutParams(0, -2, 5));
            LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(0, -2, 5);
            rightParams.setMarginStart(dp(12));
            groups.addView(right, rightParams);
        } else {
            groups.addView(left);
            append(groups, right, 8);
        }
        LinearLayout quota = panel();
        TextView quotaTitle = text(getString(R.string.dashboard_remaining), 15, true);
        quotaTitle.setAccessibilityHeading(true);
        quota.addView(quotaTitle);
        LinearLayout meterRow = rings ? row() : column();
        meterRow.setGravity(Gravity.TOP);
        five = new Meter(QuotaHistory.FIVE_HOURS, rings);
        week = new Meter(QuotaHistory.WEEKLY, rings);
        if (rings) {
            meterRow.addView(five.root, stretch());
            meterRow.addView(week.root, stretch());
        } else {
            meterRow.addView(five.root);
            append(meterRow, week.root, 8);
        }
        append(quota, meterRow, 8);
        View divider = new View(this);
        divider.setBackgroundColor(color(R.color.border));
        LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(-1, dp(1));
        line.topMargin = dp(8);
        quota.addView(divider, line);
        next = text("", 13, true);
        append(quota, next, 8);
        left.addView(quota);

        LinearLayout trends = panel();
        LinearLayout chartHeader = wide ? row() : column();
        TextView chartTitle = text(getString(R.string.dashboard_trend), 15, true);
        chartTitle.setAccessibilityHeading(true);
        if (wide) chartHeader.addView(chartTitle, stretch()); else chartHeader.addView(chartTitle);
        LinearLayout tabs = row();
        tabs.setBackground(background(R.color.background, true));
        tabs.setClipToOutline(true);
        fiveTab = button(getString(R.string.five_hours), () -> select(QuotaHistory.FIVE_HOURS));
        weekTab = button(getString(R.string.weekly), () -> select(QuotaHistory.WEEKLY));
        QuotasActionButton.styleHistorySegment(fiveTab, inter);
        QuotasActionButton.styleHistorySegment(weekTab, inter);
        tabs.addView(fiveTab, wide ? new LinearLayout.LayoutParams(-2, -2) : stretch());
        tabs.addView(weekTab, wide ? new LinearLayout.LayoutParams(-2, -2) : stretch());
        if (wide) chartHeader.addView(tabs); else append(chartHeader, tabs, 6);
        trends.addView(chartHeader);
        chart = new Chart();
        trends.addView(chart, new LinearLayout.LayoutParams(-1, dp(wide ? 105 : 118)));
        empty = text("", 13, false);
        empty.setGravity(Gravity.CENTER_VERTICAL);
        empty.setMinHeight(dp(100));
        trends.addView(empty);
        right.addView(trends);

        alerts = button("", () -> openHistory(true));
        Button history = button(getString(R.string.dashboard_open_history), () -> openHistory(false));
        QuotasActionButton.style(history, inter, QuotasActionButton.Kind.QUIET);
        append(trends, history, 8);
        QuotasActionButton.style(alerts, inter, QuotasActionButton.Kind.QUIET);
        append(wide ? left : right, alerts, 8);
    }

    @Override protected void onStart() {
        super.onStart();
        prefs.registerOnSharedPreferenceChangeListener(listener);
        refresh();
    }

    @Override protected void onStop() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener);
        handler.removeCallbacks(update);
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("window", window);
    }

    private void refresh() {
        handler.removeCallbacks(update);
        long now = System.currentTimeMillis();
        QuotaState state = QuotaState.load(this);
        QuotaSnapshot snapshot = state.snapshot(RefreshJob.refreshing);
        CodexDashboard.Reading a = CodexDashboard.window(snapshot, QuotaHistory.FIVE_HOURS, now);
        CodexDashboard.Reading b = CodexDashboard.window(snapshot, QuotaHistory.WEEKLY, now);
        five.update(a, now);
        week.update(b, now);
        reload.setEnabled(state.canRefresh() && !RefreshJob.refreshing);
        boolean offline = snapshot.state == QuotaSnapshot.State.FAILED
                && snapshot.failureReason == QuotaSnapshot.FailureReason.OFFLINE;
        status.setTextColor(color(offline ? R.color.quota_attention : R.color.text_secondary));
        if (state.reconnectRequired) status.setText(R.string.codex_reconnect_required);
        else if (!state.connected) status.setText(R.string.history_disconnected);
        else if (snapshot.state == QuotaSnapshot.State.REFRESHING) status.setText(R.string.dashboard_refreshing);
        else if (snapshot.state == QuotaSnapshot.State.FAILED
                && snapshot.failureReason != QuotaSnapshot.FailureReason.UNKNOWN) {
            status.setText(QuotaLabels.status(this, AgentProvider.CODEX, snapshot, false, now));
        } else if (state.updatedAt <= 0 || state.updatedAt > now) {
            status.setText(state.failed ? R.string.dashboard_unavailable : R.string.history_current_pending);
        } else {
            status.setText(getString(state.failed || snapshot.stale(now)
                    ? R.string.history_current_cached : R.string.history_current_seen,
                    CodexScreenLocale.observedAt(this, state.updatedAt, now)));
        }
        int upcoming = CodexDashboard.nextWindow(a, b, now);
        if (!state.canRefresh()) next.setText(R.string.dashboard_no_reset);
        else if (CodexDashboard.expired(a, now) || CodexDashboard.expired(b, now)) {
            next.setText(R.string.dashboard_wait_reset);
        } else if (upcoming == 0) next.setText(R.string.dashboard_no_reset);
        else {
            long minutes = CodexDashboard.minutesUntil(upcoming == QuotaHistory.FIVE_HOURS ? a.resetAt : b.resetAt, now);
            String delay = minutes < 60 ? getString(R.string.dashboard_minutes, minutes)
                    : minutes < 1440 ? getString(R.string.dashboard_hours, minutes / 60, minutes % 60)
                    : getString(R.string.dashboard_days, minutes / 1440, minutes % 1440 / 60);
            next.setText(getString(R.string.dashboard_next_reset, windowLabel(upcoming), delay));
        }

        fiveTab.setSelected(window == QuotaHistory.FIVE_HOURS);
        weekTab.setSelected(window == QuotaHistory.WEEKLY);
        alerts.setText(getString(R.string.dashboard_alert, CodexThresholdPreference.read(this, window)));
        // Use the same verified-account archive as the dedicated history screen.
        List<QuotaHistory.Sample> samples = QuotaState.history(this, now, QuotaHistory.RANGE);
        List<List<QuotaHistory.Point>> series = CodexDashboard.series(samples, window);
        chart.series = series;
        chart.now = now;
        chart.setVisibility(series.isEmpty() ? View.GONE : View.VISIBLE);
        empty.setVisibility(series.isEmpty() ? View.VISIBLE : View.GONE);
        if (series.isEmpty()) empty.setText(state.reconnectRequired ? R.string.codex_reconnect_required
                : !state.connected ? R.string.history_disconnected
                : QuotaState.historyStorageFailed(this) ? R.string.history_archive_unavailable
                : QuotaState.verifiedHistoryScope(this) == null ? R.string.history_archive_locked
                : R.string.history_empty);
        else {
            QuotaHistory.Point last = series.get(series.size() - 1).get(series.get(series.size() - 1).size() - 1);
            chart.setContentDescription(getString(R.string.dashboard_chart_spoken, windowLabel(window),
                    last.remaining, CodexScreenLocale.observedAt(this, last.observed, now)));
        }
        chart.invalidate();
        // Update the countdown and cached-state label without requesting anything from the network.
        handler.postDelayed(update, 15_000);
    }

    private void select(int selected) { window = selected; refresh(); }

    private void openHistory(boolean threshold) {
        startActivity(new Intent(this, QuotaHistoryActivity.class)
                .putExtra(QuotaHistoryActivity.WINDOW, window)
                .putExtra(QuotaHistoryActivity.SHOW_THRESHOLD, threshold));
    }

    private String windowLabel(int duration) {
        return getString(duration == QuotaHistory.WEEKLY ? R.string.weekly : R.string.five_hours);
    }

    private int color(int res) { return getColor(res); }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        return row;
    }
    private LinearLayout column() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }
    private LinearLayout.LayoutParams stretch() { return new LinearLayout.LayoutParams(0, -2, 1); }
    private void append(LinearLayout column, View v, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(top);
        column.addView(v, params);
    }
    private GradientDrawable background(int fill, boolean border) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color(fill));
        bg.setCornerRadius(dp(12));
        if (border) bg.setStroke(dp(1), color(R.color.border));
        return bg;
    }
    private LinearLayout panel() {
        LinearLayout panel = column();
        panel.setPadding(dp(12), dp(10), dp(12), dp(10));
        panel.setBackground(background(R.color.surface, true));
        return panel;
    }
    private TextView text(String value, int sp, boolean strong) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(sp);
        text.setTypeface(Typeface.create(inter, strong ? 700 : 400, false));
        text.setTextColor(color(strong ? R.color.text_primary : R.color.text_secondary));
        return text;
    }
    private Button button(String value, Runnable action) {
        Button button = new Button(this, null, 0);
        button.setText(value);
        QuotasActionButton.style(button, inter, QuotasActionButton.Kind.SECONDARY);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private final class Meter {
        final LinearLayout root = column();
        final TextView value = text("", 22, true);
        final TextView reset = text("", 11, false);
        final Gauge drawing;
        final int duration;

        Meter(int duration, boolean ring) {
            this.duration = duration;
            drawing = new Gauge(ring);
            TextView title = text(windowLabel(duration), 14, true);
            value.setFontFeatureSettings("'tnum'");
            if (ring) {
                drawing.configureLabel(value.getTextSize(), value.getTypeface());
                root.addView(drawing, new LinearLayout.LayoutParams(-1, dp(wide ? 84 : 102)));
                title.setGravity(Gravity.CENTER);
                reset.setGravity(Gravity.CENTER);
                root.addView(title, new LinearLayout.LayoutParams(-1, -2));
            } else {
                LinearLayout header = row();
                header.addView(title, stretch());
                header.addView(value);
                root.addView(header);
                root.addView(drawing, new LinearLayout.LayoutParams(-1, dp(13)));
            }
            root.addView(reset, new LinearLayout.LayoutParams(-1, -2));
        }

        void update(CodexDashboard.Reading window, long now) {
            Integer number = window.reading.remaining;
            String visible = number == null ? getString(R.string.dash) : getString(R.string.history_current_value, number);
            String spoken = number == null
                    ? getString(R.string.dashboard_window_unavailable, windowLabel(duration))
                    : getString(R.string.history_current_spoken, windowLabel(duration), number);
            if (drawing.ring) {
                drawing.inlineLabel = visible;
                drawing.setContentDescription(spoken);
            } else {
                value.setText(visible);
                value.setContentDescription(spoken);
            }
            reset.setText(CodexDashboard.expired(window, now) ? getString(R.string.dashboard_reset_expired)
                    : window.resetAt > 0 ? getString(R.string.dashboard_reset_at, CodexScreenLocale.resetTime(CodexDashboardActivity.this, window.resetAt, now))
                    : getString(number == null ? R.string.dashboard_unavailable : R.string.dashboard_no_reset));
            drawing.number = number;
            drawing.tone = CodexDashboard.gaugeTone(window);
            drawing.invalidate();
        }
    }

    private final class Gauge extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean ring;
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        private final Rect labelBounds = new Rect();
        private String inlineLabel, hundred, percent;
        private float labelSize, labelRadius;
        private Integer number;
        private QuotaTone tone = QuotaTone.MUTED;

        Gauge(boolean ring) {
            super(CodexDashboardActivity.this);
            this.ring = ring;
            setImportantForAccessibility(ring ? IMPORTANT_FOR_ACCESSIBILITY_YES
                    : IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void configureLabel(float nominalSize, Typeface typeface) {
            labelSize = nominalSize;
            inlineLabel = getString(R.string.dash);
            labelPaint.setTypeface(typeface);
            labelPaint.setFontFeatureSettings("'tnum'");
            labelPaint.setColor(color(R.color.text_primary));
            Locale locale = CodexScreenLocale.locale(CodexDashboardActivity.this);
            NumberFormat digits = NumberFormat.getIntegerInstance(locale);
            digits.setGroupingUsed(false);
            hundred = digits.format(100);
            percent = String.valueOf(DecimalFormatSymbols.getInstance(locale).getPercent());
            float widest = 0, tallest = 0;
            labelPaint.setTextSize(labelSize);
            for (int i = -1; i < 100; i++) {
                String candidate = i < 0 ? inlineLabel : getString(R.string.history_current_value, i);
                measureLabel(candidate, labelSize);
                widest = Math.max(widest, labelBounds.width());
                tallest = Math.max(tallest, labelBounds.height());
            }
            measureLabel(hundred, labelSize);
            float digitsWidth = labelBounds.width(), digitsHeight = labelBounds.height();
            measureLabel(percent, labelSize * .62f);
            labelRadius = CodexDashboard.gaugeLabelRadius(widest, tallest, digitsWidth, digitsHeight,
                    labelBounds.width(), labelBounds.height(), dp(1));
        }

        private void measureLabel(String label, float size) {
            labelPaint.setTextSize(size);
            labelPaint.getTextBounds(label, 0, label.length(), labelBounds);
        }

        private void drawCentered(Canvas canvas, String label, float size, float top) {
            measureLabel(label, size);
            canvas.drawText(label, -labelBounds.exactCenterX(), top - labelBounds.top, labelPaint);
        }

        private void drawLabel(Canvas canvas, float x, float y, float radius) {
            float innerRadius = radius - strokeWidth() / 2f - dp(2);
            if (innerRadius <= 0 || labelRadius <= 0) return;
            // Fit every value to one common scale, not just the value currently on screen.
            float scale = Math.min(1f, innerRadius / labelRadius);
            canvas.save();
            canvas.translate(x, y);
            canvas.scale(scale, scale);
            if (Integer.valueOf(100).equals(number)) {
                measureLabel(hundred, labelSize);
                float numberHeight = labelBounds.height();
                measureLabel(percent, labelSize * .62f);
                float top = -(numberHeight + dp(1) + labelBounds.height()) / 2f;
                drawCentered(canvas, hundred, labelSize, top);
                drawCentered(canvas, percent, labelSize * .62f, top + numberHeight + dp(1));
            } else {
                measureLabel(inlineLabel, labelSize);
                drawCentered(canvas, inlineLabel, labelSize, -labelBounds.height() / 2f);
            }
            canvas.restore();
        }

        float strokeWidth() { return dp(7); }

        float ringRadius(int width, int height) {
            return Math.max(0, Math.min(width, height) / 2f - strokeWidth() - dp(2));
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float stroke = strokeWidth(), y = getHeight() / 2f, x = getWidth() / 2f;
            float radius = ringRadius(getWidth(), getHeight());
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(stroke);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(color(R.color.border));
            if (ring) c.drawCircle(x, y, radius, p);
            else c.drawLine(stroke, y, getWidth() - stroke, y, p);
            if (number == null) {
                if (ring) drawLabel(c, x, y, radius);
                return;
            }
            p.setColor(color(QuotaLabels.toneColor(tone)));
            if (ring) {
                if (number == 0) c.drawPoint(x, y - radius, p);
                else c.drawArc(x - radius, y - radius, x + radius, y + radius,
                        -90, 360f * number / 100, false, p);
                drawLabel(c, x, y, radius);
            } else {
                float start = getLayoutDirection() == LAYOUT_DIRECTION_RTL ? getWidth() - stroke : stroke;
                float end = getWidth() - start;
                if (number == 0) c.drawPoint(start, y, p);
                else c.drawLine(start, y, start + (end - start) * number / 100, y, p);
            }
        }
    }

    private final class Chart extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        List<List<QuotaHistory.Point>> series = Collections.emptyList();
        long now;

        Chart() {
            super(CodexDashboardActivity.this);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float left = dp(35), right = getWidth() - dp(5), top = dp(13), bottom = getHeight() - dp(23);
            if (right <= left || bottom <= top) return;
            p.setStrokeWidth(dp(1));
            p.setTextSize(dp(10));
            p.setTypeface(inter);
            for (int level : new int[]{100, 50, 0}) {
                float y = bottom - (bottom - top) * level / 100;
                p.setColor(color(R.color.border));
                c.drawLine(left, y, right, y, p);
                p.setColor(color(R.color.text_secondary));
                p.setTextAlign(Paint.Align.RIGHT);
                c.drawText(getString(R.string.history_current_value, level), left - dp(5), y + dp(3), p);
            }
            long start = now - QuotaHistory.RANGE;
            SimpleDateFormat label = CodexScreenLocale.axisTime(CodexDashboardActivity.this);
            p.setColor(color(R.color.text_secondary));
            int divisions = right - left < dp(245) ? 2 : 4;
            for (int i = 0; i <= divisions; i++) {
                p.setTextAlign(i == 0 ? Paint.Align.LEFT : i == divisions ? Paint.Align.RIGHT : Paint.Align.CENTER);
                c.drawText(label.format(new Date(start + QuotaHistory.RANGE * i / divisions)),
                        left + (right - left) * i / divisions, getHeight() - dp(5), p);
            }
            p.setColor(color(R.color.accent));
            p.setStrokeWidth(dp(2));
            p.setStrokeCap(Paint.Cap.ROUND);
            for (List<QuotaHistory.Point> segment : series) {
                float lastX = 0, lastY = 0;
                for (int i = 0; i < segment.size(); i++) {
                    QuotaHistory.Point point = segment.get(i);
                    float x = left + (right - left) * (point.observed - start) / QuotaHistory.RANGE;
                    float y = bottom - (bottom - top) * point.remaining / 100;
                    if (i > 0) c.drawLine(lastX, lastY, x, y, p);
                    else if (segment.size() == 1) c.drawCircle(x, y, dp(2), p);
                    lastX = x;
                    lastY = y;
                }
            }
        }
    }
}
