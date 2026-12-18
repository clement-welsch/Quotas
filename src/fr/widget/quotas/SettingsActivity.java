package fr.widget.quotas;

import android.app.Activity;
import android.app.Dialog;
import android.app.LocaleManager;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.LocaleList;
import android.util.TypedValue;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.RadioGroup;
import android.widget.RadioButton;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class SettingsActivity extends Activity {
    private static final int ROOT = 0, SYNC = 1, TUTORIALS = 2, HOME = 3, ABOUT = 4, NOTIFICATIONS = 5, LOCK_SCREEN = 6, LANGUAGE = 7, THRESHOLD_TUTORIAL = 8;
    private static final int LICENSES = 9, CODEX_LICENSE = 10, CODEX_NOTICE = 11, JEMALLOC_LICENSE = 12, CODEX_THIRD_PARTY = 13;
    private static final String LOCKSTAR_STORE =
            "https://galaxystore.samsung.com/detail/com.samsung.systemui.lockstar";
    private static final String GOOD_LOCK_PLAY =
            "https://play.google.com/store/apps/details?id=com.samsung.android.goodlock";
    private static final int[] INTERVALS = {15, 30, 60, 0};
    private int screen;
    private LinearLayout page;
    private Typeface inter;
    private Dialog whatsNewDialog;
    private Dialog historyGesturesDialog;
    private Dialog windowThresholdDialog;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        inter = getResources().getFont(R.font.inter);
        show(state == null ? ROOT : state.getInt("screen", ROOT));
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("screen", screen);
        super.onSaveInstanceState(state);
    }
    @Override protected void onDestroy() {
        if (whatsNewDialog != null) whatsNewDialog.dismiss();
        if (historyGesturesDialog != null) historyGesturesDialog.dismiss();
        if (windowThresholdDialog != null) windowThresholdDialog.dismiss();
        super.onDestroy();
    }
    @Override public void onBackPressed() {
        if (screen == ROOT) super.onBackPressed();
        else if (screen == LICENSES) show(ABOUT);
        else if (screen == CODEX_LICENSE || screen == CODEX_NOTICE || screen == JEMALLOC_LICENSE || screen == CODEX_THIRD_PARTY) show(LICENSES);
        else show((screen == HOME || screen == LOCK_SCREEN || screen == THRESHOLD_TUTORIAL) ? TUTORIALS : ROOT);
    }
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
    private void show(int target) {
        screen = target;
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.background));
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(28), dp(24), dp(24));
        scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            page.setPadding(dp(24), dp(28) + insets.getSystemWindowInsetTop(),
                    dp(24), dp(24) + insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(scroll);
        if (target == ROOT) {
            heading(R.string.settings_title);
            action(R.string.settings_sync, () -> show(SYNC));
            action(R.string.settings_notifications, () -> show(NOTIFICATIONS));
            action(R.string.settings_tutorials, () -> show(TUTORIALS));
            action(R.string.settings_language, () -> show(LANGUAGE));
            action(R.string.settings_about, () -> show(ABOUT));
            action(R.string.whats_new_title, () -> whatsNewDialog = WhatsNewDialog.show(this));
        } else if (target == SYNC) {
            heading(R.string.settings_sync);
            paragraph(getString(R.string.settings_sync_interval));
            RadioGroup choices = new RadioGroup(this);
            choices.setOrientation(RadioGroup.VERTICAL);
            int current = SettingsPreferences.refreshMinutes(this);
            for (int i = 0; i < INTERVALS.length; i++) {
                int interval = INTERVALS[i];
                RadioButton item = new RadioButton(this);
                item.setId(i + 100);
                item.setMinHeight(dp(48));
                item.setTextColor(getColor(R.color.text_primary));
                item.setText(interval == 0 ? getString(R.string.settings_sync_manual)
                        : getString(R.string.settings_sync_minutes, interval));
                choices.addView(item);
                if (interval == current) choices.check(item.getId());
            }
            choices.setOnCheckedChangeListener((group, id) -> {
                if (id >= 100 && id < 100 + INTERVALS.length)
                    SettingsPreferences.setRefreshMinutes(this, INTERVALS[id - 100]);
            });
            page.addView(choices);
            paragraph(getString(R.string.settings_sync_note));
        } else if (target == NOTIFICATIONS) {
            heading(R.string.settings_notifications);
            Switch notifications = new Switch(this);
            notifications.setText(R.string.settings_notifications_master);
            notifications.setTextColor(getColor(R.color.text_primary));
            notifications.setTypeface(inter);
            notifications.setMinHeight(dp(48));
            notifications.setChecked(SettingsPreferences.notifications(this));
            notifications.setOnCheckedChangeListener((button, checked) ->
                    SettingsPreferences.setNotifications(this, checked));
            page.addView(notifications, new LinearLayout.LayoutParams(-1, -2));
            paragraph(getString(R.string.settings_notifications_note));
            action(R.string.settings_window_thresholds, () -> windowThresholdDialog = WindowThresholdDialog.show(this, inter));
        } else if (target == TUTORIALS) {
            heading(R.string.settings_tutorials);
            action(R.string.settings_home_widget, () -> show(HOME));
            if (offersLockStarTutorial())
                action(R.string.settings_lock_widget, () -> show(LOCK_SCREEN));
            action(R.string.tutorial_threshold_title, () -> show(THRESHOLD_TUTORIAL));
            action(R.string.history_gestures_intro_title,
                    () -> historyGesturesDialog = HistoryGesturesDialog.show(this, inter));
        } else if (target == THRESHOLD_TUTORIAL) {
            heading(R.string.tutorial_threshold_title);
            paragraph(getString(R.string.tutorial_threshold_default));
            paragraph(getString(R.string.tutorial_threshold_steps, getString(R.string.settings_notifications),
                    getString(R.string.settings_window_thresholds), getString(R.string.settings_window_threshold_use_shared),
                    getString(R.string.settings_window_threshold_save)));
            paragraph(getString(R.string.tutorial_threshold_history));
            action(R.string.settings_window_thresholds, () -> windowThresholdDialog = WindowThresholdDialog.show(this, inter));
        } else if (target == LOCK_SCREEN) {
            heading(R.string.settings_lock_widget);
            action(R.string.settings_lock_store, () -> openStore(LOCKSTAR_STORE));
            action(R.string.settings_good_lock_play, () -> openStore(GOOD_LOCK_PLAY));
            paragraph(getString(R.string.settings_lock_steps, getString(R.string.codex_lock_widget)));
            paragraph(getString(R.string.settings_lock_note));
        } else if (target == HOME) {
            heading(R.string.settings_home_widget);
            paragraph(getString(R.string.settings_home_steps));
            if (AppWidgetManager.getInstance(this).isRequestPinAppWidgetSupported())
                action(R.string.settings_pin, this::pin);
        } else if (target == LANGUAGE) {
            showLanguage();
        } else if (target == ABOUT) {
            heading(R.string.settings_about);
            try {
                PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
                paragraph(getString(R.string.settings_version, info.versionName,
                        Long.toString(info.getLongVersionCode())));
            } catch (PackageManager.NameNotFoundException ignored) {}
            action(R.string.settings_licenses_title, () -> show(LICENSES));
        } else if (target == LICENSES) {
            heading(R.string.settings_licenses_title);
            action(R.string.settings_licenses_codex, () -> show(CODEX_LICENSE));
            action(R.string.settings_licenses_notice, () -> show(CODEX_NOTICE));
            action(R.string.settings_licenses_jemalloc, () -> show(JEMALLOC_LICENSE));
            action(R.string.settings_licenses_codex_third_party, () -> show(CODEX_THIRD_PARTY));
        } else if (target == CODEX_LICENSE) {
            showLicense(R.string.settings_licenses_codex, "Codex-LICENSE.txt");
        } else if (target == CODEX_NOTICE) {
            showLicense(R.string.settings_licenses_notice, "Codex-NOTICE.txt");
        } else if (target == JEMALLOC_LICENSE) {
            showLicense(R.string.settings_licenses_jemalloc, "Codex-jemalloc-COPYING.txt");
        } else if (target == CODEX_THIRD_PARTY) {
            showLicense(R.string.settings_licenses_codex_third_party, "Codex-THIRD-PARTY-INDEX.txt");
        }
    }

    private void showLicense(int title, String file) {
        heading(title);
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(getAssets().open(file), StandardCharsets.UTF_8))) {
            StringBuilder body = new StringBuilder();
            for (String line; (line = reader.readLine()) != null; ) body.append(line).append('\n');
            TextView content = paragraph(body.toString());
            content.setTextIsSelectable(true);
            content.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        } catch (IOException unavailable) {
            paragraph(getString(R.string.settings_licenses_unavailable));
        }
    }

    private ImageButton backArrow() {
        ImageButton back = new ImageButton(this, null, 0);
        back.setImageResource(R.drawable.ic_history_back);
        back.setColorFilter(getColor(R.color.text_primary));
        back.setContentDescription(getString(R.string.settings_back));
        back.setScaleType(ImageView.ScaleType.CENTER);
        TypedValue ripple = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)
                && ripple.resourceId != 0) back.setBackgroundResource(ripple.resourceId);
        back.setFocusable(true);
        back.setOnClickListener(v -> onBackPressed());
        return back;
    }
    private boolean offersLockStarTutorial() {
        // Only the Galaxy S23 Ultra flow has been observed. Samsung alone is not enough.
        if (!"samsung".equalsIgnoreCase(Build.MANUFACTURER)
                || !Build.MODEL.toUpperCase(java.util.Locale.ROOT).startsWith("SM-S918")) return false;
        ComponentName widget = new ComponentName(this, QuotaWidget.LockScreen.class);
        for (android.appwidget.AppWidgetProviderInfo info :
                AppWidgetManager.getInstance(this).getInstalledProvidersForPackage(getPackageName(), null)) {
            if (widget.equals(info.provider)) return true;
        }
        return false;
    }
    private void openStore(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(this, R.string.settings_store_unavailable, Toast.LENGTH_LONG).show();
        }
    }
    private void showLanguage() {
        heading(R.string.settings_language);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            paragraph(getString(R.string.settings_language_legacy));
            return;
        }
        LocaleManager manager = getSystemService(LocaleManager.class);
        if (manager == null) {
            paragraph(getString(R.string.settings_language_unavailable));
            return;
        }
        String[] tags = {"", "de", "en", "es", "fr", "pt-BR", "ru", "ar", "ja", "zh-Hans"};
        LocaleList current = manager.getApplicationLocales();
        String selected = current.isEmpty() ? "" : current.get(0).toLanguageTag();
        java.util.Locale uiLocale = getResources().getConfiguration().getLocales().get(0);
        android.widget.EditText query = new android.widget.EditText(this);
        query.setSingleLine(true);
        query.setHint(R.string.settings_language_search);
        query.setTextColor(getColor(R.color.text_primary));
        query.setHintTextColor(getColor(R.color.text_secondary));
        query.setTypeface(inter);
        query.setMinHeight(dp(48));
        page.setFocusableInTouchMode(true);
        page.addView(query, new LinearLayout.LayoutParams(-1, -2));
        page.requestFocus();

        RadioGroup choices = new RadioGroup(this);
        choices.setOrientation(RadioGroup.VERTICAL);
        RadioButton[] radios = new RadioButton[tags.length];
        String[] searchableNames = new String[tags.length];
        int selectedIndex = -1;
        for (int i = 0; i < tags.length; i++) {
            RadioButton radio = new RadioButton(this);
            radios[i] = radio;
            radio.setId(200 + i);
            if (i == 0) {
                radio.setText(R.string.settings_language_system);
                searchableNames[i] = "";
            } else {
                java.util.Locale locale = java.util.Locale.forLanguageTag(tags[i]);
                String nativeName = locale.getDisplayName(locale);
                radio.setText(nativeName.substring(0, 1).toUpperCase(locale) + nativeName.substring(1));
                searchableNames[i] = languageSearchKey(nativeName + " " + locale.getDisplayName(uiLocale)
                        + " " + locale.getDisplayName(java.util.Locale.ENGLISH) + " " + tags[i]);
                if (selectedIndex < 0 && !selected.isEmpty() && locale.getCountry().isEmpty() && locale.getScript().isEmpty()
                        && locale.getLanguage().equals(current.get(0).getLanguage())) selectedIndex = i;
            }
            if (tags[i].equalsIgnoreCase(selected)) selectedIndex = i;
            radio.setTextColor(getColor(R.color.text_primary));
            radio.setMinHeight(dp(48));
            choices.addView(radio);
        }
        if (selectedIndex >= 0) choices.check(radios[selectedIndex].getId());
        choices.setOnCheckedChangeListener((group, id) -> {
            int index = id - 200;
            if (index >= 0 && index < tags.length)
                manager.setApplicationLocales(LocaleList.forLanguageTags(tags[index]));
        });
        page.addView(choices);
        TextView noMatch = paragraph(getString(R.string.settings_language_no_match));
        noMatch.setVisibility(android.view.View.GONE);
        query.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String needle = languageSearchKey(s.toString());
                boolean found = false;
                for (int i = 1; i < tags.length; i++) {
                    boolean matches = searchableNames[i].contains(needle);
                    radios[i].setVisibility(matches ? android.view.View.VISIBLE : android.view.View.GONE);
                    found |= matches;
                }
                // The system reset remains reachable even with no matches.
                noMatch.setVisibility(found ? android.view.View.GONE : android.view.View.VISIBLE);
            }
            @Override public void afterTextChanged(android.text.Editable editable) {}
        });
        paragraph(getString(R.string.settings_language_supported_fallback));
    }

    private static String languageSearchKey(String text) {
        return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(java.util.Locale.ROOT).trim();
    }

    private void pin() {
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        if (!manager.isRequestPinAppWidgetSupported()
                || !manager.requestPinAppWidget(new ComponentName(this, QuotaWidget.class), null, null))
            Toast.makeText(this, R.string.settings_pin_fallback, Toast.LENGTH_LONG).show();
    }
    private void heading(int resource) {
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        toolbar.addView(backArrow(), new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView text = new TextView(this);
        text.setText(resource);
        text.setTextColor(getColor(R.color.text_primary));
        text.setTextSize(24);
        text.setTypeface(Typeface.create(inter, 700, false));
        text.setAccessibilityHeading(true);
        LinearLayout.LayoutParams title = new LinearLayout.LayoutParams(0, -2, 1);
        title.setMarginStart(dp(8));
        toolbar.addView(text, title);
        LinearLayout.LayoutParams toolbarParams = new LinearLayout.LayoutParams(-1, -2);
        toolbarParams.bottomMargin = dp(8);
        page.addView(toolbar, toolbarParams);
    }
    private TextView paragraph(String value) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextColor(getColor(R.color.text_primary));
        text.setTextSize(16);
        text.setTypeface(inter);
        text.setPadding(0, dp(12), 0, dp(12));
        page.addView(text);
        return text;
    }
    private void action(int resource, Runnable task) {
        Button button = new Button(this, null, 0);
        button.setText(resource);
        QuotasActionButton.style(button, inter, QuotasActionButton.Kind.SECONDARY);
        button.setMinHeight(dp(48));
        button.setOnClickListener(v -> task.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        page.addView(button, params);
    }
}
