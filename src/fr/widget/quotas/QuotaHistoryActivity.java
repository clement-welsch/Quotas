package fr.widget.quotas;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.List;

public final class QuotaHistoryActivity extends Activity {
    static final String WINDOW = "window";
    static final String SHOW_THRESHOLD = "show_threshold";
    private static final String PERIOD = "history_period";
    private static final String EXPORT_AT = "history_export_at";
    private static final String EXPORT_RANGE = "history_export_range";
    private static final String EXPORT_SCOPE = "history_export_scope";
    private static final int CREATE_CSV = 610;
    private boolean demo;
    private long demoNow;
    private long exportAt;
    private long exportRange;
    private String exportScope;
    private static final String HISTORY_UI_PREFS = "history_ui";
    private static final String HISTORY_GESTURES_INTRO = "gestures_intro_v1";
    private static final long RECENT = 0;
    private boolean openedForThreshold;
    private Dialog gesturesIntro;
    private long range = RECENT;
    private Button recentRange;
    private Button zoomReset;
    private TextView chartDates;
    private Button dayRange;
    private Button weekRange;
    private SharedPreferences prefs;
    private Typeface inter;
    private int duration = QuotaHistory.FIVE_HOURS;
    private Button five;
    private Button week;
    private TextView summary;
    private TextView currentTitle;
    private TextView currentValue;
    private TextView currentSource;
    private TextView legend;
    private LinearLayout hourPanel;
    private TextView hourChange;
    private TextView hourSpan;
    private TextView hourDrop;
    private TextView hourDropSpan;
    private Button threshold;
    private TrendView trend;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (store, key) -> {
        if (QuotaState.HISTORY_UPDATED.equals(key) || QuotaState.affectsReading(key)) refresh();
    };

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(CodexScreenLocale.wrap(base));
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        demo = getIntent().getBooleanExtra(DemoActivity.DEMO, false);
        long initialDemoTime = getIntent().getLongExtra(DemoActivity.DEMO_NOW, System.currentTimeMillis());
        demoNow = state == null ? initialDemoTime : state.getLong(DemoActivity.DEMO_NOW, initialDemoTime);
        int selected = state == null ? getIntent().getIntExtra(WINDOW, QuotaHistory.FIVE_HOURS)
                : state.getInt(WINDOW);
        if (selected == QuotaHistory.WEEKLY) duration = QuotaHistory.WEEKLY;
        if (state != null) {
            long savedRange = state.getLong(PERIOD, RECENT);
            if (savedRange == QuotaHistory.RANGE || savedRange == QuotaHistory.WEEK_RANGE) range = savedRange;
        }
        if (state != null) {
            exportAt = state.getLong(EXPORT_AT);
            exportRange = state.getLong(EXPORT_RANGE);
            exportScope = state.getString(EXPORT_SCOPE);
        }
        if (!demo) prefs = QuotaState.preferences(this);
        inter = getResources().getFont(R.font.inter);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.background));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(8), dp(20), dp(12));
        scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            page.setPadding(dp(20), dp(8) + insets.getSystemWindowInsetTop(),
                    dp(20), dp(12) + insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(scroll);

        android.widget.ImageButton back = new android.widget.ImageButton(this, null, 0);
        back.setImageResource(R.drawable.ic_history_back);
        back.setColorFilter(getColor(R.color.text_primary));
        back.setContentDescription(getString(R.string.history_back));
        back.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        TypedValue ripple = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)
                && ripple.resourceId != 0) back.setBackgroundResource(ripple.resourceId);
        back.setOnClickListener(v -> finish());
        back.setFocusable(true);
        int target = getResources().getDimensionPixelSize(R.dimen.refresh_target);
        LinearLayout navigation = new LinearLayout(this);
        navigation.setGravity(android.view.Gravity.CENTER_VERTICAL);
        navigation.addView(back, new LinearLayout.LayoutParams(target, target));

        LinearLayout tabs = new LinearLayout(this);
        five = windowTab(R.string.history_quota_five, () -> select(QuotaHistory.FIVE_HOURS));
        week = windowTab(R.string.history_quota_week, () -> select(QuotaHistory.WEEKLY));
        tabs.addView(five, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(week, new LinearLayout.LayoutParams(0, -2, 1));
        navigation.addView(tabs, new LinearLayout.LayoutParams(0, -2, 1));
        Button more = new Button(this, null, 0);
        more.setPadding(0, 0, 0, 0);
        more.setText("⋮");
        more.setTextColor(getColor(R.color.text_primary));
        more.setTextSize(24);
        more.setGravity(android.view.Gravity.CENTER);
        if (ripple.resourceId != 0) more.setBackgroundResource(ripple.resourceId);
        more.setContentDescription(getString(R.string.history_more_actions));
        more.setOnClickListener(v -> showHistoryActions(more));
        more.setFocusable(true);
        navigation.addView(more, new LinearLayout.LayoutParams(target, target));
        page.addView(navigation, new LinearLayout.LayoutParams(-1, -2));
        if (demo) {
            more.setVisibility(View.GONE);
            TextView notice = label(R.string.demo_disclaimer, 16, true);
            notice.setAccessibilityHeading(true);
            page.addView(notice);
        }

        LinearLayout header = new LinearLayout(this);
        android.content.res.Configuration config = getResources().getConfiguration();
        boolean stackReading = config.screenWidthDp < 360 || config.fontScale > 1.15f;
        header.setOrientation(stackReading ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        header.setGravity(stackReading ? android.view.Gravity.START : android.view.Gravity.CENTER_VERTICAL);
        header.setBaselineAligned(false);
        addCurrentReading(header, stackReading);
        LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(-1, -2);
        headerParams.topMargin = dp(8);
        headerParams.bottomMargin = dp(12);
        page.addView(header, headerParams);

        LinearLayout chart = new LinearLayout(this);
        chart.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable panel = new GradientDrawable();
        panel.setColor(getColor(R.color.surface_elevated));
        panel.setCornerRadius(getResources().getDimension(R.dimen.card_radius));
        chart.setBackground(panel);
        addRangeSelector(chart);

        summary = label(0, 13, false);
        summary.setPadding(dp(12), 0, dp(12), dp(4));
        summary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        chart.addView(summary);
        chartDates = label(0, 12, false);
        chartDates.setPadding(dp(12), 0, dp(12), dp(4));
        chart.addView(chartDates);
        trend = new TrendView();
        chart.addView(trend, new LinearLayout.LayoutParams(-1, dp(212)));
        zoomReset = button(R.string.history_zoom_reset, () -> trend.resetZoom());
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(-1, -2);
        resetParams.setMargins(dp(12), 0, dp(12), dp(6));
        chart.addView(zoomReset, resetParams);
        legend = label(R.string.history_legend, 12, false);
        legend.setPadding(dp(12), 0, dp(12), dp(10));
        chart.addView(legend);
        addHourPanel(chart);
        page.addView(chart, new LinearLayout.LayoutParams(-1, -2));

        threshold = button(R.string.history_threshold_edit, this::editThreshold);
        LinearLayout.LayoutParams thresholdParams = new LinearLayout.LayoutParams(-1, -2);
        thresholdParams.topMargin = dp(8);
        page.addView(threshold, thresholdParams);
        if (demo) threshold.setVisibility(View.GONE);
        openedForThreshold = !demo && getIntent().getBooleanExtra(SHOW_THRESHOLD, false);
        if (openedForThreshold && state == null) {
            getIntent().removeExtra(SHOW_THRESHOLD);
            editThreshold();
        }
    }

    private Button windowTab(int text, Runnable click) {
        Button tab = new Button(this, null, 0) {
            private final Paint indicator = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                if (!isSelected()) return;
                float center = getWidth() / 2f;
                float half = Math.min(center, dp(22));
                indicator.setColor(getColor(R.color.accent));
                canvas.drawRoundRect(center - half, getHeight() - dp(3), center + half,
                        getHeight(), dp(2), dp(2), indicator);
            }

            @Override protected void drawableStateChanged() {
                super.drawableStateChanged();
                invalidate();
            }
        };
        tab.setText(text);
        QuotasActionButton.style(tab, inter, QuotasActionButton.Kind.QUIET);
        tab.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_selected}, {}},
                new int[]{getColor(R.color.accent), getColor(R.color.text_secondary)}));
        if (android.os.Build.VERSION.SDK_INT >= 29) tab.setForceDarkAllowed(false);
        tab.setOnClickListener(v -> click.run());
        return tab;
    }

    @Override public void onStart() {
        super.onStart();
        if (!demo) prefs.registerOnSharedPreferenceChangeListener(listener);
        refresh();
        showGesturesIntroOnce();
    }

    private void showGesturesIntroOnce() {
        // Do not stack a tutorial on top of a threshold editor opened by a shortcut.
        if (openedForThreshold || isFinishing()) return;
        SharedPreferences ui = getSharedPreferences(HISTORY_UI_PREFS, MODE_PRIVATE);
        if (ui.getBoolean(HISTORY_GESTURES_INTRO, false)) return;
        gesturesIntro = HistoryGesturesDialog.show(this, inter);
        // Screen preferences are independent of account data and persist through Codex logout.
        ui.edit().putBoolean(HISTORY_GESTURES_INTRO, true).apply();
    }

    @Override protected void onDestroy() {
        if (gesturesIntro != null) gesturesIntro.dismiss();
        super.onDestroy();
    }

    @Override public void onStop() {
        if (!demo) prefs.unregisterOnSharedPreferenceChangeListener(listener);
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        if (demo) state.putLong(DemoActivity.DEMO_NOW, demoNow);
        state.putInt(WINDOW, duration);
        state.putLong(PERIOD, range);
        state.putLong(EXPORT_AT, exportAt);
        state.putLong(EXPORT_RANGE, exportRange);
        state.putString(EXPORT_SCOPE, exportScope);
        super.onSaveInstanceState(state);
    }

    private long exportPeriod() {
        // Zoom is display-only. The menu names the actual CSV window explicitly.
        return range == QuotaHistory.RANGE ? QuotaHistory.RANGE : QuotaHistory.WEEK_RANGE;
    }

    private void showHistoryActions(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, getString(R.string.history_export, getString(
                exportPeriod() == QuotaHistory.WEEK_RANGE
                        ? R.string.history_period_week : R.string.history_period_day)));
        String verifiedScope = QuotaState.verifiedHistoryScope(this);
        menu.getMenu().add(0, 2, 1, R.string.history_erase_archive).setEnabled(verifiedScope != null);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) beginCsvExport();
            else if (item.getItemId() == 2 && verifiedScope != null) confirmHistoryErase(verifiedScope);
            return true;
        });
        menu.show();
    }

    private void confirmHistoryErase(String verifiedScope) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.history_erase_archive)
                .setMessage(R.string.history_erase_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.history_erase_archive, (dialog, selected) -> {
                    Context app = getApplicationContext();
                    RefreshJob.ACCOUNT_WORKER.submit(() -> {
                        boolean erased = QuotaState.eraseHistory(app, verifiedScope);
                        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(app,
                                erased ? R.string.history_erase_success : R.string.history_erase_failed,
                                Toast.LENGTH_SHORT).show());
                    });
                }).show();
    }

    private List<QuotaHistory.Sample> exportSamples(long at, long period, String scope) {
        if (demo || !QuotaState.load(this).canRefresh()) return Collections.emptyList();
        return QuotaState.history(this, at, period, scope);
    }

    private void beginCsvExport() {
        if (exportAt != 0) return;
        long at = System.currentTimeMillis();
        String scope = QuotaState.verifiedHistoryScope(this);
        if (!QuotaHistoryCsv.hasValues(exportSamples(at, exportPeriod(), scope))) {
            Toast.makeText(this, R.string.history_export_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        exportScope = scope;
        if (exportScope == null) return;
        exportAt = at;
        exportRange = exportPeriod();
        String suffix = getString(exportRange == QuotaHistory.WEEK_RANGE
                ? R.string.history_export_suffix_week : R.string.history_export_suffix_day);
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date(at));
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/csv")
                .putExtra(Intent.EXTRA_TITLE, "quotas-codex-" + day + "-" + suffix + ".csv");
        try {
            startActivityForResult(create, CREATE_CSV);
        } catch (ActivityNotFoundException e) {
            exportAt = 0;
            exportScope = null;
            Toast.makeText(this, R.string.history_export_error, Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent intent) {
        super.onActivityResult(requestCode, resultCode, intent);
        if (requestCode != CREATE_CSV) return;
        long at = exportAt;
        long period = exportRange;
        exportAt = 0;
        String scope = exportScope;
        exportScope = null;
        if (resultCode != RESULT_OK || intent == null || intent.getData() == null || at == 0
                || !CodexSession.sameScope(scope, QuotaState.verifiedHistoryScope(this))) return;
        List<QuotaHistory.Sample> samples = exportSamples(at, period, scope);
        if (!QuotaHistoryCsv.hasValues(samples)) {
            Toast.makeText(this, R.string.history_export_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        android.content.Context app = getApplicationContext();
        ContentResolver resolver = app.getContentResolver();
        Uri file = intent.getData();
        if (!"content".equals(file.getScheme())) {
            Toast.makeText(this, R.string.history_export_error, Toast.LENGTH_SHORT).show();
            return;
        }
        new Thread(() -> {
            int message = R.string.history_export_saved;
            try (OutputStream output = resolver.openOutputStream(file, "wt")) {
                if (output == null) throw new IOException("No output stream");
                output.write(QuotaHistoryCsv.encode(samples).getBytes(StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException e) {
                message = R.string.history_export_error;
            }
            int result = message;
            new Handler(Looper.getMainLooper()).post(
                    () -> Toast.makeText(app, result, Toast.LENGTH_SHORT).show());
        }, "codex-history-export").start();
    }

    private void select(int selected) {
        if (duration != selected) trend.resetZoom();
        duration = selected;
        refresh();
    }

    private void addRangeSelector(LinearLayout chart) {
        TextView heading = label(R.string.history_evolution, 17, true);
        heading.setPadding(dp(12), dp(10), dp(12), dp(4));
        heading.setAccessibilityHeading(true);
        chart.addView(heading);

        LinearLayout segments = new LinearLayout(this);
        GradientDrawable rail = new GradientDrawable();
        rail.setColor(getColor(R.color.background));
        rail.setCornerRadius(getResources().getDimension(R.dimen.card_radius));
        segments.setBackground(rail);
        segments.setClipToOutline(true);
        recentRange = button(R.string.history_period_recent, () -> selectRange(RECENT));
        dayRange = button(R.string.history_period_day, () -> selectRange(QuotaHistory.RANGE));
        weekRange = button(R.string.history_period_week, () -> selectRange(QuotaHistory.WEEK_RANGE));
        for (Button segment : new Button[]{recentRange, dayRange, weekRange}) {
            QuotasActionButton.styleHistorySegment(segment, inter);
            segment.setMinWidth(0);
            segment.setMinimumWidth(0);
            segments.addView(segment, new LinearLayout.LayoutParams(0, -2, 1));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(dp(12), 0, dp(12), dp(8));
        chart.addView(segments, params);
    }

    private void selectRange(long next) {
        if (range == next) return;
        range = next;
        trend.resetZoom();
        refresh();
    }

    private void refresh() {
        tab(five, R.string.history_quota_five, duration == QuotaHistory.FIVE_HOURS);
        tab(week, R.string.history_quota_week, duration == QuotaHistory.WEEKLY);
        boolean wide = range == QuotaHistory.WEEK_RANGE;
        boolean recent = range == RECENT;
        tab(recentRange, R.string.history_period_recent, recent);
        tab(dayRange, R.string.history_period_day, !wide && !recent);
        tab(weekRange, R.string.history_period_week, wide);
        int thresholdPercent = demo ? 20 : CodexThresholdPreference.read(this, duration);
        threshold.setText(getString(R.string.history_threshold_button, thresholdPercent));
        threshold.setContentDescription(getString(R.string.history_threshold_description, thresholdPercent));
        long now = demo ? demoNow : System.currentTimeMillis();
        QuotaState state = demo ? null : QuotaState.load(this);
        if (demo) {
            String window = getString(duration == QuotaHistory.FIVE_HOURS ? R.string.five_hours : R.string.weekly);
            currentTitle.setText(getString(R.string.history_current_title, window));
            int remaining = duration == QuotaHistory.FIVE_HOURS
                    ? DemoData.FIVE_REMAINING : DemoData.WEEK_REMAINING;
            currentValue.setText(getString(R.string.history_current_value, remaining));
            currentValue.setTextColor(getColor(QuotaLabels.toneColor(QuotaTone.forRemaining(remaining))));
            currentValue.setContentDescription(getString(R.string.history_current_spoken, window, remaining));
            currentSource.setText(R.string.demo_disclaimer);
        } else showCurrentReading(state, now);
        boolean connected = demo || state.canRefresh();
        long lookback = recent ? QuotaHistory.WEEK_RANGE : range;
        List<QuotaHistory.Sample> samples = demo ? DemoData.history(now, lookback)
                : connected ? QuotaState.history(this, now, lookback) : Collections.emptyList();
        HistoryViewport domain = recent ? HistoryViewport.recent(samples, duration)
                : new HistoryViewport(now - range, now);
        int count = 0;
        int low = 100;
        int high = 0;
        for (QuotaHistory.Sample sample : samples) {
            QuotaHistory.Point point = sample.point(duration);
            if (point == null || domain == null || !domain.contains(point.observed)) continue;
            count++;
            low = Math.min(low, point.remaining);
            high = Math.max(high, point.remaining);
        }
        QuotaHistoryHour hour = count == 0 ? null : QuotaHistoryHour.calculate(samples, duration, now);
        showHourPanel(hour, count > 0);
        trend.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
        legend.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
        trend.update(samples, count == 0 ? null : domain, thresholdPercent, hour);
        if (count == 0) {
            trend.clearCursor();
            summary.setText(!connected ? R.string.history_disconnected
                    : QuotaState.historyStorageFailed(this) ? R.string.history_archive_unavailable
                    : QuotaState.verifiedHistoryScope(this) == null ? R.string.history_archive_locked
                    : R.string.history_empty);
        } else {
            summary.setText(recent ? getResources().getQuantityString(R.plurals.history_recent_count, count, count)
                    : count == 1 ? getString(wide ? R.string.history_one_sample_week : R.string.history_one_sample)
                    : getString(wide ? R.string.history_summary_week : R.string.history_summary, count, low, high));
        }
    }

    private void addHourPanel(LinearLayout chart) {
        hourPanel = new LinearLayout(this);
        hourPanel.setOrientation(LinearLayout.VERTICAL);
        hourPanel.setPadding(dp(12), 0, dp(12), dp(12));
        hourPanel.setVisibility(View.GONE);
        View divider = new View(this);
        divider.setBackgroundColor(getColor(R.color.border));
        LinearLayout.LayoutParams rule = new LinearLayout.LayoutParams(-1, dp(1));
        rule.bottomMargin = dp(8);
        hourPanel.addView(divider, rule);

        TextView heading = label(R.string.history_hour_heading, 14, true);
        heading.setAccessibilityHeading(true);
        hourPanel.addView(heading);
        hourChange = label(0, 20, true);
        hourChange.setFontFeatureSettings("'tnum'");
        hourPanel.addView(hourChange);
        hourSpan = label(0, 12, false);
        hourPanel.addView(hourSpan);
        hourDrop = label(0, 13, true);
        hourDrop.setTextColor(getColor(R.color.history_drop_highlight));
        hourDrop.setPadding(0, dp(4), 0, 0);
        hourPanel.addView(hourDrop);
        hourDropSpan = label(0, 12, false);
        hourPanel.addView(hourDropSpan);
        chart.addView(hourPanel, new LinearLayout.LayoutParams(-1, -2));
    }

    private void showHourPanel(QuotaHistoryHour hour, boolean hasHistory) {
        hourPanel.setVisibility(hasHistory ? View.VISIBLE : View.GONE);
        hourChange.setVisibility(hour == null ? View.GONE : View.VISIBLE);
        hourDrop.setVisibility(hour != null && hour.largestDrop() > 0 ? View.VISIBLE : View.GONE);
        hourDropSpan.setVisibility(hourDrop.getVisibility());
        if (!hasHistory) return;
        if (hour == null) {
            hourSpan.setText(R.string.history_hour_insufficient);
            return;
        }
        java.text.DateFormat clock = CodexScreenLocale.time(this);
        int delta = hour.change();
        int changeLabel = delta < 0 ? R.plurals.history_hour_down
                : delta > 0 ? R.plurals.history_hour_up : R.plurals.history_hour_flat;
        hourChange.setText(getResources().getQuantityString(changeLabel, Math.abs(delta), Math.abs(delta)));
        hourSpan.setText(getString(R.string.history_hour_span, hour.first.remaining, hour.last.remaining,
                clock.format(new Date(hour.first.observed)), clock.format(new Date(hour.last.observed))));
        int drop = hour.largestDrop();
        if (drop > 0) {
            hourDrop.setText(getResources().getQuantityString(R.plurals.history_hour_drop, drop, drop));
            hourDropSpan.setText(getString(R.string.history_hour_drop_span, clock.format(new Date(hour.dropStart.observed)),
                    clock.format(new Date(hour.dropEnd.observed))));
        }
    }

    private void addCurrentReading(LinearLayout header, boolean stacked) {
        // A read-only data tile, not a control: no outline, ripple, focus or click action.
        currentValue = label(0, 34, true);
        currentValue.setTypeface(Typeface.create(inter, 800, false));
        currentValue.setFontFeatureSettings("'tnum'");
        currentValue.setGravity(android.view.Gravity.CENTER);
        currentValue.setMaxLines(1);
        currentValue.setPadding(dp(4), 0, dp(4), 0);
        currentValue.setAutoSizeTextTypeUniformWithConfiguration(14, 34, 1, TypedValue.COMPLEX_UNIT_SP);
        currentValue.setClickable(false);
        currentValue.setFocusable(false);
        currentValue.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        currentValue.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        int surface = getColor(R.color.surface_elevated) & 0x00FFFFFF;
        GradientDrawable tile = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xD6000000 | surface, 0x69000000 | surface});
        tile.setCornerRadius(getResources().getDimension(R.dimen.card_radius));
        currentValue.setBackground(tile);
        currentValue.setElevation(dp(2));

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        TextView heading = label(R.string.history_title, 24, true);
        heading.setAccessibilityHeading(true);
        heading.setGravity(android.view.Gravity.START);
        details.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        currentTitle = label(0, 13, false);
        currentTitle.setGravity(android.view.Gravity.START);
        details.addView(currentTitle, new LinearLayout.LayoutParams(-1, -2));
        currentSource = label(0, 12, false);
        currentSource.setGravity(android.view.Gravity.START);
        details.addView(currentSource, new LinearLayout.LayoutParams(-1, -2));
        header.addView(details, stacked ? new LinearLayout.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(0, -2, 1));

        int size = dp(84);
        LinearLayout.LayoutParams tileParams = stacked
                ? new LinearLayout.LayoutParams(-1, size)
                : new LinearLayout.LayoutParams(size, size);
        if (stacked) tileParams.topMargin = dp(8);
        else tileParams.setMarginStart(dp(12));
        header.addView(currentValue, tileParams);
    }

    private void showCurrentReading(QuotaState state, long now) {
        String window = getString(duration == QuotaHistory.FIVE_HOURS ? R.string.five_hours : R.string.weekly);
        currentTitle.setText(getString(R.string.history_current_title, window));
        HistoryCurrentReading reading = HistoryCurrentReading.forWindow(state.snapshot(false), duration, now);
        currentValue.setTextColor(getColor(QuotaLabels.toneColor(reading.tone())));
        if (reading.remaining == null) {
            currentValue.setText(R.string.dash);
            currentValue.setContentDescription(getString(R.string.history_current_unavailable));
            currentSource.setText(!state.canRefresh() ? R.string.history_current_disconnected
                    : reading.observedAt == 0 ? R.string.history_current_pending : R.string.history_current_unavailable);
        } else {
            currentValue.setText(getString(R.string.history_current_value, reading.remaining));
            currentValue.setContentDescription(getString(R.string.history_current_spoken, window, reading.remaining));
            String time = CodexScreenLocale.observedAt(this, reading.observedAt, now);
            currentSource.setText(getString(reading.cached ? R.string.history_current_cached
                    : R.string.history_current_seen, time));
        }
    }

    private void tab(Button button, int label, boolean selected) {
        button.setSelected(selected);
        button.setContentDescription(selected ? getString(R.string.history_selected, getString(label))
                : getString(label));
    }

    private void editThreshold() {
        final int thresholdWindow = duration;
        String windowName = getString(thresholdWindow == QuotaHistory.FIVE_HOURS
                ? R.string.five_hours : R.string.weekly);
        boolean independent = CodexThresholdPreference.independent(this);
        String editorTitle = independent
                ? getString(R.string.history_window_threshold_title, windowName)
                : getString(R.string.history_shared_threshold_title);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(12), dp(24), dp(8));
        TextView value = label(0, 20, true);
        value.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        form.addView(value);
        SeekBar slider = new SeekBar(this);
        slider.setMin(CodexThresholdPreference.MIN);
        slider.setMax(CodexThresholdPreference.MAX);
        slider.setMinHeight(dp(48));
        slider.setProgress(CodexThresholdPreference.read(this, thresholdWindow));
        slider.setContentDescription(editorTitle);
        value.setText(getString(R.string.history_threshold_value, slider.getProgress()));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                value.setText(getString(R.string.history_threshold_value, progress));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        form.addView(slider, new LinearLayout.LayoutParams(-1, -2));
        form.addView(label(independent ? R.string.history_window_threshold_help
                : R.string.history_shared_threshold_help, 14, false));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(editorTitle)
                .setView(form)
                .setPositiveButton(R.string.history_threshold_save, (d, which) -> {
                    CodexThresholdPreference.save(this, thresholdWindow, slider.getProgress());
                    refresh();
                })
                .setNegativeButton(R.string.history_cancel, null)
                .create();
        dialog.show();
        QuotasActionButton.style(dialog.getButton(AlertDialog.BUTTON_POSITIVE), inter,
                QuotasActionButton.Kind.PRIMARY);
        QuotasActionButton.style(dialog.getButton(AlertDialog.BUTTON_NEGATIVE), inter,
                QuotasActionButton.Kind.SECONDARY);
    }

    private TextView label(int text, int sp, boolean bold) {
        TextView label = new TextView(this);
        if (text != 0) label.setText(text);
        label.setTextSize(sp);
        label.setTextColor(getColor(bold ? R.color.text_primary : R.color.text_secondary));
        label.setTypeface(Typeface.create(inter, bold ? 700 : 500, false));
        return label;
    }

    private Button button(int text, Runnable click) {
        Button button = new Button(this, null, 0);
        button.setText(text);
        QuotasActionButton.style(button, inter, QuotasActionButton.Kind.SECONDARY);
        button.setOnClickListener(v -> click.run());
        return button;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class TrendView extends View {
        private List<QuotaHistory.Sample> samples = Collections.emptyList();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cursorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int touchSlop = ViewConfiguration.get(QuotaHistoryActivity.this).getScaledTouchSlop();
        private QuotaHistory.Point cursor;
        private ValueAnimator cursorAnimator;
        private float reveal = 1f;
        private float downX;
        private float downY;
        private boolean scrubbing;
        private boolean panning;
        private float panX;
        private boolean scrolling;
        private HistoryViewport base;
        private HistoryViewport visible;
        private boolean zoomed;
        private boolean multiTouch;
        private final ScaleGestureDetector pinch = new ScaleGestureDetector(QuotaHistoryActivity.this,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override public boolean onScaleBegin(ScaleGestureDetector detector) {
                        return visible != null;
                    }

                    @Override public boolean onScale(ScaleGestureDetector detector) {
                        float left = dp(52);
                        float right = getWidth() - dp(14);
                        if (right > left) zoom(detector.getScaleFactor(), (detector.getFocusX() - left) / (right - left));
                        return true;
                    }
                });
        private int thresholdPercent;
        private QuotaHistoryHour hour;
        private final SimpleDateFormat hourFormat = CodexScreenLocale.axisTime(QuotaHistoryActivity.this);
        private final SimpleDateFormat dayFormat = CodexScreenLocale.axisDay(QuotaHistoryActivity.this);
        private final SimpleDateFormat datedHour = CodexScreenLocale.datedAxisTime(QuotaHistoryActivity.this);

        TrendView() {
            super(QuotaHistoryActivity.this);
            pinch.setQuickScaleEnabled(false);
            pinch.setStylusScaleEnabled(false);
            setFocusable(true);
            setClickable(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setContentDescription(getString(R.string.history_cursor_help));
            paint.setTypeface(inter);
            paint.setTextSize(dp(12));
            cursorPaint.setTypeface(Typeface.create(inter, 700, false));
            cursorPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 15,
                    getResources().getDisplayMetrics()));
        }

        void update(List<QuotaHistory.Sample> values, HistoryViewport domain, int thresholdValue, QuotaHistoryHour hour) {
            samples = values;
            this.hour = hour;
            base = domain;
            if (base == null) zoomed = false;
            visible = zoomed && visible != null ? base.clamp(visible.start, visible.span()) : base;
            zoomed = base != null && visible.span() < base.span();
            thresholdPercent = thresholdValue;
            TimeZone zone = TimeZone.getDefault();
            hourFormat.setTimeZone(zone);
            dayFormat.setTimeZone(zone);
            datedHour.setTimeZone(zone);
            if (cursor != null) setCursor(HistoryChartCursor.nearby(visibleSamples(), duration, cursor.observed, 0), false);
            updateZoomControls();
            invalidate();
        }

        private List<QuotaHistory.Sample> visibleSamples() {
            if (visible == null) return Collections.emptyList();
            if (!zoomed && range != RECENT) return samples;
            List<QuotaHistory.Sample> result = new java.util.ArrayList<>();
            for (QuotaHistory.Sample sample : samples) {
                if (visible.contains(sample.observed)) result.add(sample);
            }
            return result;
        }

        void zoom(double factor, double focus) {
            if (base == null || visible == null) return;
            visible = visible.scaleWithin(base, factor, focus);
            zoomed = visible.span() < base.span();
            if (cursor == null) setContentDescription(getString(
                    zoomed ? R.string.history_zoom_help : R.string.history_cursor_help));
            if (cursor != null && !visible.contains(cursor.observed)) clearCursor();
            updateZoomControls();
            invalidate();
        }

        private boolean panBy(double fraction) {
            if (!zoomed || base == null) return false;
            HistoryViewport next = visible.panWithin(base, fraction);
            if (next.start == visible.start) return false;
            visible = next;
            if (cursor != null && !visible.contains(cursor.observed)) clearCursor();
            updateZoomControls();
            invalidate();
            return true;
        }

        void resetZoom() {
            visible = base;
            zoomed = false;
            clearCursor();
            updateZoomControls();
        }

        private void updateZoomControls() {
            boolean available = visible != null;
            zoomReset.setVisibility(available && zoomed ? View.VISIBLE : View.GONE);
            chartDates.setVisibility(available && (range == RECENT || zoomed) ? View.VISIBLE : View.GONE);
            if (chartDates.getVisibility() == View.VISIBLE) {
                List<QuotaHistory.Sample> readings = visibleSamples();
                long first = visible.start;
                long last = visible.end;
                if (!zoomed && !readings.isEmpty()) {
                    for (QuotaHistory.Sample sample : readings) {
                        if (sample.point(duration) != null) {
                            first = sample.observed;
                            break;
                        }
                    }
                    for (int i = readings.size() - 1; i >= 0; i--) {
                        QuotaHistory.Sample sample = readings.get(i);
                        if (sample.point(duration) != null) {
                            last = sample.observed;
                            break;
                        }
                    }
                }
                String start = datedHour.format(new Date(first));
                String end = datedHour.format(new Date(last));
                chartDates.setText(start.equals(end) ? start : getString(R.string.history_zoom_dates, start, end));
            }
        }

        void clearCursor() {
            if (cursorAnimator != null) {
                cursorAnimator.cancel();
                cursorAnimator = null;
            }
            cursor = null;
            reveal = 1f;
            setContentDescription(getString(zoomed ? R.string.history_zoom_help : R.string.history_cursor_help));
            invalidate();
        }

        private void setCursor(QuotaHistory.Point point, boolean animated) {
            if (cursor == point) return;
            if (point == null) {
                if (cursor != null) clearCursor();
                return;
            }
            if (cursor == null && animated && ValueAnimator.areAnimatorsEnabled()) {
                cursorAnimator = ValueAnimator.ofFloat(0.35f, 1f);
                cursorAnimator.setDuration(125L);
                cursorAnimator.addUpdateListener(animator -> {
                    reveal = (float) animator.getAnimatedValue();
                    invalidate();
                });
                cursorAnimator.start();
            }
            cursor = point;
            setContentDescription(getString(R.string.history_cursor_point, cursor.remaining,
                    cursorTime()));
            invalidate();
        }

        private String cursorTime() {
            return (range != QuotaHistory.RANGE || zoomed ? datedHour : hourFormat)
                    .format(new Date(cursor.observed));
        }

        private void pick(float x) {
            float left = dp(52);
            float right = getWidth() - dp(14);
            if (right <= left || visible == null) return;
            double fraction = (x - left) / (right - left);
            long time = visible.at(fraction);
            setCursor(HistoryChartCursor.nearby(visibleSamples(), duration, time, QuotaHistory.MAX_GAP), true);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) multiTouch = false;
            if (action == MotionEvent.ACTION_POINTER_DOWN) {
                multiTouch = true;
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            pinch.onTouchEvent(event);
            if (multiTouch) {
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                    multiTouch = false;
                }
                return true; // Releasing either finger must not select a different reading.
            }
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    downX = event.getX();
                    downY = event.getY();
                    scrolling = false;
                    scrubbing = false;
                    panning = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (scrolling) return false;
                    float dx = Math.abs(event.getX() - downX);
                    float dy = Math.abs(event.getY() - downY);
                    if (!scrubbing && !panning && dy > touchSlop && dy >= dx) {
                        scrolling = true;
                        clearCursor();
                        return false;
                    }
                    if (!scrubbing && !panning && dx > touchSlop && dx > dy) {
                        if (zoomed) {
                            panning = true;
                            panX = downX;
                            clearCursor();
                        } else {
                            scrubbing = true;
                        }
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    if (panning) {
                        float plotWidth = getWidth() - dp(52) - dp(14);
                        if (plotWidth > 0) panBy((panX - event.getX()) / plotWidth);
                        panX = event.getX();
                    } else if (scrubbing) pick(event.getX());
                    return true;
                case MotionEvent.ACTION_UP:
                    getParent().requestDisallowInterceptTouchEvent(false);
                    if (scrolling) return false;
                    if (panning) return true;
                    pick(event.getX());
                    if (!scrubbing) performClick();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    getParent().requestDisallowInterceptTouchEvent(false);
                    clearCursor();
                    return true;
                default:
                    return true;
            }
        }

        @Override public boolean performClick() {
            super.performClick();
            if (cursor != null) announceForAccessibility(getContentDescription());
            return true;
        }

        private boolean step(boolean forward) {
            QuotaHistory.Point next = HistoryChartCursor.step(visibleSamples(), duration, cursor, forward);
            if (next == null) return false;
            setCursor(next, false);
            announceForAccessibility(getContentDescription());
            return true;
        }

        @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && step(false)) return true;
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && step(true)) return true;
            return super.onKeyDown(keyCode, event);
        }

        private QuotaHistory.Point zoomTarget() {
            if (cursor != null) return cursor;
            return HistoryChartCursor.step(visibleSamples(), duration, null, false);
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setScrollable(true);
            if (visible != null && visible.span() > HistoryViewport.MIN_SPAN && zoomTarget() != null) {
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                        R.id.history_accessible_zoom, getString(R.string.history_zoom_in)));
            }
            if (zoomed && visible.start > base.start) {
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                        R.id.history_accessible_earlier, getString(R.string.history_pan_earlier)));
            }
            if (zoomed && visible.end < base.end) {
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                        R.id.history_accessible_later, getString(R.string.history_pan_later)));
            }
            if (HistoryChartCursor.step(visibleSamples(), duration, cursor, true) != null) {
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
            }
            if (HistoryChartCursor.step(visibleSamples(), duration, cursor, false) != null) {
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
            }
        }

        @Override public boolean performAccessibilityAction(int action, Bundle arguments) {
            if (action == R.id.history_accessible_zoom && visible != null) {
                QuotaHistory.Point point = zoomTarget();
                if (point == null) return false;
                zoom(2.0, (double) (point.observed - visible.start) / visible.span());
                setCursor(point, false);
                announceForAccessibility(getContentDescription());
                return true;
            }
            if (action == R.id.history_accessible_earlier || action == R.id.history_accessible_later) {
                boolean moved = panBy(action == R.id.history_accessible_earlier ? -0.5 : 0.5);
                if (moved) announceForAccessibility(chartDates.getText());
                return moved;
            }
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) return step(true);
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) return step(false);
            return super.performAccessibilityAction(action, arguments);
        }

        private float timeX(long time, float left, float right) {
            return left + (float) ((double) (time - visible.start) / visible.span()) * (right - left);
        }

        private float remainingY(int value, float top, float bottom) {
            return bottom - value * (bottom - top) / 100f;
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float left = dp(52);
            float right = getWidth() - dp(14);
            float bubbleHeight = Math.max(dp(25), cursorPaint.descent() - cursorPaint.ascent() + dp(8));
            float top = dp(11) + bubbleHeight;
            float bottom = getHeight() - dp(30);
            if (right <= left || bottom <= top || visible == null) return;
            int textColor = getColor(R.color.text_primary);
            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setStrokeWidth(dp(1));
            for (int level : new int[]{100, 50, 0}) {
                float y = remainingY(level, top, bottom);
                paint.setColor(0xFF626D8C);
                canvas.drawLine(left, y, right, y, paint);
                paint.setColor(textColor);
                canvas.drawText(getString(R.string.history_current_value, level), left - dp(6), y - (paint.ascent() + paint.descent()) / 2, paint);
            }
            // Use a horizontal dashed line; confirmed renewals remain vertical.
            float thresholdY = remainingY(thresholdPercent, top, bottom);
            paint.setColor(getColor(R.color.quota_attention));
            paint.setStrokeWidth(dp(2));
            for (float mark = left; mark < right; mark += dp(12)) {
                canvas.drawLine(mark, thresholdY, Math.min(right, mark + dp(7)), thresholdY, paint);
            }
            canvas.save();
            canvas.clipRect(left, top - dp(5), right, bottom + dp(5));
            QuotaHistory.Point previous = null;
            QuotaHistory.Point lastAvailable = null;
            for (QuotaHistory.Sample sample : samples) {
                if (range == RECENT && !base.contains(sample.observed)) continue;
                QuotaHistory.Point point = sample.point(duration);
                if (point != null) {
                    boolean sameZeroWindow = QuotaHistory.repeatedZero(lastAvailable, point);
                    long zeroEnd = QuotaHistory.zeroPlateauEnd(lastAvailable, point);
                    if (zeroEnd != 0L) {
                        float endX = timeX(zeroEnd, left, right);
                        paint.setColor(0xFFC4BDFF);
                        paint.setStrokeWidth(dp(2));
                        canvas.drawLine(timeX(lastAvailable.observed, left, right), bottom, endX, bottom, paint);
                        // Hollow point: scheduled boundary confirmed by the following window,
                        // not a sample taken at that exact moment.
                        paint.setStyle(Paint.Style.STROKE);
                        canvas.drawCircle(endX, bottom, dp(4), paint);
                        paint.setStyle(Paint.Style.FILL);
                    }
                    if (QuotaHistory.renewed(lastAvailable, point)) {
                        float split = timeX(lastAvailable.reset, left, right);
                        paint.setStrokeWidth(dp(1));
                        paint.setColor(0xFFF7BF8E);
                        for (float mark = top; mark < bottom; mark += dp(9)) {
                            canvas.drawLine(split, mark, split, Math.min(bottom, mark + dp(5)), paint);
                        }
                    }
                    float x = timeX(point.observed, left, right);
                    float y = remainingY(point.remaining, top, bottom);
                    paint.setColor(0xFFC4BDFF);
                    QuotaHistory.Point lineFrom = sameZeroWindow ? lastAvailable : previous;
                    boolean highlight = hour != null && hour.highlights(lineFrom, point);
                    if (sameZeroWindow || QuotaHistory.connected(lineFrom, point)) {
                        if (highlight) paint.setColor(getColor(R.color.history_drop_highlight));
                        paint.setStrokeWidth(dp(highlight ? 4 : 2));
                        canvas.drawLine(timeX(lineFrom.observed, left, right),
                                remainingY(lineFrom.remaining, top, bottom), x, y, paint);
                    }
                    if (!sameZeroWindow || zoomed || range == RECENT) {
                        // Smaller markers at the week scale; single and disconnected observations stay visible.
                        canvas.drawCircle(x, y, dp(range == QuotaHistory.WEEK_RANGE && !zoomed ? 2 : 4), paint);
                    }
                    lastAvailable = point;
                }
                previous = point;
            }
            canvas.restore();
            drawTimeAxis(canvas, left, right, bottom);
            if (cursor != null) drawCursor(canvas, left, right, top, bottom, bubbleHeight);
        }

        private void drawTimeAxis(Canvas canvas, float left, float right, float bottom) {
            if (visible.span() > QuotaHistory.RANGE) {
                drawDayAxis(canvas, left, right, bottom);
                return;
            }
            final long interval = visible.tickInterval();
            long localTime = visible.end + hourFormat.getTimeZone().getOffset(visible.end);
            long lastTick = visible.end - Math.floorMod(localTime, interval);
            float tickSpacing = (right - left) * interval / visible.span();
            float labelWidth = paint.measureText("00:00");
            int labelEvery = Math.max(1, (int) Math.ceil((labelWidth + dp(6)) / tickSpacing));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setStrokeWidth(dp(1));
            int tickIndex = 0;
            for (long tick = lastTick; tick >= visible.start; tick -= interval, tickIndex++) {
                float x = timeX(tick, left, right);
                paint.setColor(0xFF626D8C);
                canvas.drawLine(x, bottom, x, bottom + dp(4), paint);
                if (tickIndex % labelEvery == 0
                        && x - labelWidth / 2f >= left - dp(5)
                        && x + labelWidth / 2f <= getWidth() - dp(4)) {
                    paint.setColor(getColor(R.color.text_secondary));
                    canvas.drawText(hourFormat.format(new Date(tick)), x, bottom + dp(17), paint);
                }
            }
        }

        private void drawDayAxis(Canvas canvas, float left, float right, float bottom) {
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setStrokeWidth(dp(1));
            float previousLabelLeft = getWidth() - dp(4);
            for (long midnight : QuotaHistory.localMidnights(visible.end, dayFormat.getTimeZone())) {
                if (!visible.contains(midnight)) continue;
                float x = timeX(midnight, left, right);
                paint.setColor(0xFF626D8C);
                canvas.drawLine(x, bottom, x, bottom + dp(4), paint);
                String date = dayFormat.format(new Date(midnight));
                float halfWidth = paint.measureText(date) / 2f;
                if (x + halfWidth <= previousLabelLeft && x - halfWidth >= left - dp(5)) {
                    paint.setColor(getColor(R.color.text_secondary));
                    canvas.drawText(date, x, bottom + dp(17), paint);
                    previousLabelLeft = x - halfWidth - dp(6);
                }
            }
        }

        private void drawCursor(Canvas canvas, float left, float right, float top, float bottom,
                                float bubbleHeight) {
            float x = timeX(cursor.observed, left, right);
            float y = remainingY(cursor.remaining, top, bottom);
            int alpha = Math.round(reveal * 255);
            cursorPaint.setColor(getColor(R.color.accent));
            cursorPaint.setAlpha(alpha);
            cursorPaint.setStrokeWidth(dp(1));
            canvas.drawLine(x, top, x, bottom, cursorPaint);
            canvas.drawCircle(x, y, dp(5), cursorPaint);
            String text = getString(R.string.history_cursor_value, cursor.remaining,
                    cursorTime());
            float width = cursorPaint.measureText(text) + dp(16);
            float center = Math.max(dp(8) + width / 2f, Math.min(getWidth() - dp(8) - width / 2f, x));
            float bubbleTop = dp(4);
            canvas.drawRoundRect(center - width / 2, bubbleTop, center + width / 2,
                    bubbleTop + bubbleHeight, dp(8), dp(8), cursorPaint);
            cursorPaint.setColor(getColor(R.color.background));
            cursorPaint.setAlpha(alpha);
            cursorPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(text, center, bubbleTop + (bubbleHeight - cursorPaint.ascent() - cursorPaint.descent()) / 2,
                    cursorPaint);
        }
    }
}
