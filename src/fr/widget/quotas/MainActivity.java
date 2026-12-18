package fr.widget.quotas;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RemoteViews;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Future;

public class MainActivity extends Activity {
    private static final int RESET_PERMISSION = 31;
    private List<AgentProvider> providers;
    private AgentProvider activeProvider;
    private AlertDialog providerDialog;
    private boolean offeredInitialChoice;
    private boolean whatsNewLauncherRoute;
    private boolean resumed;
    private Dialog whatsNewDialog;
    private boolean trackingSwipe;
    private float downX;
    private float downY;
    private Typeface inter;
    private ScrollView scroll;
    private LinearLayout actions;
    private LinearLayout card;
    private TextView status;
    private boolean managementExpanded;
    private SharedPreferences prefs;
    private SharedPreferences copilotPrefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener copilotListener = (shared, key) -> {
        if (activeProvider == AgentProvider.COPILOT) showQuotas();
    };
    private Future<?> accountTask;
    private boolean signingOut;
    private int accountAction;
    private final CodexSignIn login = CodexSignIn.INSTANCE;
    private final java.util.function.Consumer<CodexSignIn.State> loginObserver = this::renderLogin;
    private final Runnable refreshCompletion = () -> {
        if (activeProvider == AgentProvider.CODEX) {
            showQuotas();
            if (!accountBusy()) showActions();
        }
    };

    private boolean accountBusy() {
        return signingOut || accountTask != null || login.hasScreen();
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceListener = (shared, key) -> {
        showQuotas();
        if (!accountBusy() && (key == null || QuotaState.CONNECTED.equals(key)
                || QuotaState.RECONNECT_REQUIRED.equals(key))) showActions();
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        // Android can restore this launcher task with saved state after replacing the APK.
        whatsNewLauncherRoute = isLauncherEntry(getIntent());
        providers = getResources().getBoolean(R.bool.multi_provider_enabled)
                ? Arrays.asList(AgentProvider.values()) : Arrays.asList(AgentProvider.CODEX);
        activeProvider = appProvider();
        inter = getResources().getFont(R.font.inter);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.background));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(28), dp(24), dp(24));
        scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            page.setPadding(dp(24), dp(28) + insets.getSystemWindowInsetTop(),
                    dp(24), dp(24) + insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(scroll);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.launcher_icon);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int iconSize = getResources().getDimensionPixelSize(R.dimen.refresh_target);
        header.addView(logo, new LinearLayout.LayoutParams(iconSize, iconSize));
        TextView heading = label(getString(R.string.app_name), 24, getColor(R.color.text_primary));
        heading.setTypeface(Typeface.create(inter, 700, false));
        heading.setAccessibilityHeading(true);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(0, -2, 1f);
        headingParams.setMarginStart(getResources().getDimensionPixelSize(R.dimen.space_md));
        header.addView(heading, headingParams);
        android.widget.ImageButton settings = new android.widget.ImageButton(this);
        settings.setImageResource(R.drawable.ic_settings);
        settings.setContentDescription(getString(R.string.settings_title));
        settings.setBackgroundResource(android.R.drawable.list_selector_background);
        settings.setOnClickListener(v -> {
            if (!accountBusy()) startActivity(new Intent(this, SettingsActivity.class));
        });
        header.addView(settings, new LinearLayout.LayoutParams(dp(48), dp(48)));
        page.addView(header);

        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.topMargin = getResources().getDimensionPixelSize(R.dimen.space_lg);
        page.addView(card, cardParams);
        actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        page.addView(actions);
        status = label("", 14, getColor(R.color.text_secondary));
        status.setPadding(0, dp(8), 0, dp(8));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        page.addView(status);

        prefs = QuotaState.preferences(this);
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener);
        copilotPrefs = CopilotStore.prefs(this);
        copilotPrefs.registerOnSharedPreferenceChangeListener(copilotListener);
        showQuotas();
        showActions();
    }

    @Override protected void onStart() {
        super.onStart();
        login.attach(loginObserver);
        RefreshJob.COMPLETIONS.subscribe(refreshCompletion);
    }

    @Override protected void onStop() {
        RefreshJob.COMPLETIONS.unsubscribe(refreshCompletion);
        login.detach(loginObserver);
        super.onStop();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // Capture the route before onResume consumes a widget ID from the Intent.
        whatsNewLauncherRoute = isLauncherEntry(intent);
        if (!whatsNewLauncherRoute && whatsNewDialog != null) whatsNewDialog.dismiss();
    }

    @Override public void onResume() {
        super.onResume();
        resumed = true;
        login.returnedToForeground();
        Intent intent = getIntent();
        if (intent != null && intent.hasExtra(AppWidgetManager.EXTRA_APPWIDGET_ID)) {
            int id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
            intent.removeExtra(AppWidgetManager.EXTRA_APPWIDGET_ID);
            AgentProvider opened = QuotaWidget.selected(this, id);
            if (opened != null) AppProviderSelection.remember(this, opened);
        }
        AgentProvider restored = !accountBusy() ? appProvider() : activeProvider;
        boolean changed = activeProvider != restored;
        activeProvider = restored;
        showQuotas();
        if (!accountBusy()) {
            showActions();
            if (changed) status.setText("");
        }
        if (!offeredInitialChoice && !accountBusy() && ProviderNavigation.needsInitialChoice(
                providers, AppProviderSelection.last(this))) {
            offeredInitialChoice = true;
            openProviderPicker(true);
        }
        QuotaWidget.render(this);
        refreshActiveProvider();
        offerWhatsNewWhenReady();
    }

    @Override protected void onPause() {
        resumed = false;
        super.onPause();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) offerWhatsNewWhenReady();
    }

    private void offerWhatsNewWhenReady() {
        // A warm/restored launcher task can regain focus without another onNewIntent.
        // Leave unseen notes pending while another screen, provider picker or login owns focus.
        if (!resumed || !hasWindowFocus() || (whatsNewDialog != null && whatsNewDialog.isShowing())) return;
        whatsNewDialog = WhatsNewDialog.offer(this, whatsNewLauncherRoute, accountBusy() || providerDialog != null);
    }

    private static boolean isLauncherEntry(Intent intent) {
        return intent != null && WhatsNewPolicy.isLauncherRoute(Intent.ACTION_MAIN.equals(intent.getAction()),
                intent.hasCategory(Intent.CATEGORY_LAUNCHER), intent.getData() != null,
                intent.hasExtra(AppWidgetManager.EXTRA_APPWIDGET_ID));
    }

    private AgentProvider appProvider() {
        return ProviderNavigation.resolve(providers, AppProviderSelection.last(this), AgentProvider.CODEX);
    }

    private void activateProvider(AgentProvider provider) {
        AppProviderSelection.remember(this, provider);
        if (activeProvider == provider) return;
        activeProvider = provider;
        status.setText("");
        showQuotas();
        showActions();
        refreshActiveProvider();
    }

    private void refreshActiveProvider() {
        if (activeProvider == AgentProvider.CODEX) {
            RefreshJob.request(this, false);
        } else {
            CopilotStore.Reading reading = CopilotStore.reading(this);
            if (reading.configured && reading.observed == 0) CopilotRefreshJob.request(this);
        }
    }

    private void openCopilotSettings() {
        startActivity(new Intent(this, CopilotActivity.class));
    }

    private void openProviderPicker(boolean initial) {
        if (providers.size() < 2 || accountBusy() || providerDialog != null) return;
        CharSequence[] names = new CharSequence[providers.size()];
        for (int i = 0; i < names.length; i++) names[i] = getString(providers.get(i).name);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(initial ? R.string.initial_provider : R.string.choose_provider)
                .setSingleChoiceItems(names, providers.indexOf(activeProvider), (dialog, index) -> {
                    activateProvider(providers.get(index));
                    dialog.dismiss();
                });
        if (initial) {
            builder.setNegativeButton(R.string.keep_current_provider,
                    (dialog, ignored) -> AppProviderSelection.remember(this, activeProvider));
        } else {
            builder.setNegativeButton(android.R.string.cancel, null);
        }
        providerDialog = builder.create();
        providerDialog.setOnDismissListener(dialog -> providerDialog = null);
        providerDialog.show();
        QuotasActionButton.style(providerDialog.getButton(AlertDialog.BUTTON_NEGATIVE),
                inter, QuotasActionButton.Kind.SECONDARY);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (providers.size() < 2 || accountBusy() || providerDialog != null) {
            trackingSwipe = false;
            return super.dispatchTouchEvent(event);
        }
        if (action == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
            float width = getWindow().getDecorView().getWidth();
            // The screen edges remain available for Android's Back gesture.
            trackingSwipe = downX >= dp(24) && downX <= width - dp(24);
        } else if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN) {
            trackingSwipe = false;
        } else if (action == MotionEvent.ACTION_UP && trackingSwipe) {
            trackingSwipe = false;
            int direction = ProviderNavigation.swipeDirection(event.getX() - downX, event.getY() - downY, dp(64));
            if (getWindow().getDecorView().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) direction = -direction;
            AgentProvider target = ProviderNavigation.neighbor(providers, activeProvider, direction);
            if (target != activeProvider) {
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                activateProvider(target);
                return true;
            }
        }
        return super.dispatchTouchEvent(event);
    }

    private void showQuotas() {
        QuotaState state = QuotaState.load(this);
        card.removeAllViews();
        card.setVisibility(login.hasScreen() ? View.GONE : View.VISIBLE);
        if (login.hasScreen()) {
            return;
        }
        AgentProvider provider = activeProvider;
        CopilotStore.Reading copilot = provider == AgentProvider.COPILOT ? CopilotStore.reading(this) : null;
        RemoteViews preview = copilot != null ? AgentCard.renderCopilot(this, copilot, false)
                : AgentCard.render(this, QuotaCards.forProvider(provider, state, RefreshJob.refreshing),
                        R.layout.quota_widget, provider);
        View view = preview.apply(this, card);
        View refreshButton = view.findViewById(R.id.refresh);
        if (provider == AgentProvider.CODEX) {
            refreshButton.setOnClickListener(v -> {
                if (state.canRefresh()) refresh();
                else if (!accountBusy()) signIn();
            });
        } else if (copilot != null) {
            refreshButton.setOnClickListener(v -> {
                if (!copilot.configured) openCopilotSettings();
                else status.setText(CopilotRefreshJob.request(this)
                        ? R.string.refresh_requested : R.string.copilot_failed);
            });
        }
        if (providers.size() > 1) {
            view.findViewById(R.id.provider_chevron).setVisibility(View.VISIBLE);
            View selector = view.findViewById(R.id.provider_selector);
            selector.setContentDescription(getString(R.string.switch_provider_accessibility, getString(provider.name)));
            selector.setFocusable(true);
            selector.setOnClickListener(v -> openProviderPicker(false));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = getResources().getDimensionPixelSize(R.dimen.space_md);
        card.addView(view, params);
    }

    private void showActions() {
        if (login.hasScreen()) return;
        actions.removeAllViews();
        if (activeProvider == AgentProvider.COPILOT) {
            button(getString(R.string.copilot_beta), QuotasActionButton.Kind.PRIMARY, this::openCopilotSettings);
            button(getString(R.string.copilot_pin), () -> pin(CopilotWidget.class));
            return;
        }
        QuotaState state = QuotaState.load(this);
        if (state.reconnectRequired || canOfferManualReconnect(state)) {
            button(getString(R.string.login_ui_offer_reconnect), QuotasActionButton.Kind.WARNING_PRIMARY,
                    state.reconnectRequired ? this::signIn : this::reconnectAfterRefreshFailure);
            return;
        }
        Runnable openHistory = () -> startActivity(new Intent(this, QuotaHistoryActivity.class));
        if (state.canRefresh()) {
            button(getString(R.string.codex_open_fullscreen), QuotasActionButton.Kind.PRIMARY,
                    () -> startActivity(new Intent(this, CodexDashboardActivity.class)));
            addConnectedShortcuts(openHistory);
            Button more = actionButton(getString(managementExpanded
                    ? R.string.home_fewer_actions : R.string.home_more_actions),
                    QuotasActionButton.Kind.QUIET, () -> {
                        managementExpanded = !managementExpanded;
                        showActions();
                        View disclosure = actions.findViewWithTag("home_more_actions");
                        if (disclosure != null) disclosure.requestFocus();
                    });
            more.setTag("home_more_actions");
            appendAction(more);
            if (!managementExpanded) return;
            button(getString(ResetNotifications.enabled(this) ? R.string.reset_disable : R.string.reset_enable),
                    this::toggleResetNotifications);
            button(getString(ThresholdNotifications.enabled(this) ? R.string.threshold_disable : R.string.threshold_enable),
                    this::toggleThresholdNotifications);
            button(getString(R.string.login_ui_sign_out), QuotasActionButton.Kind.QUIET, this::signOut);
        } else {
            button(getString(R.string.login_ui_connect), QuotasActionButton.Kind.PRIMARY, this::signIn);
            button(getString(R.string.history_title), openHistory);
            if (state.connected) button(getString(R.string.login_ui_sign_out), QuotasActionButton.Kind.QUIET, this::signOut);
            button(getString(R.string.add_widget), () -> pin(QuotaWidget.class));
        }
        button(getString(R.string.demo_open), () ->
                startActivity(new Intent(this, DemoActivity.class)));
    }

    private static final int THRESHOLD_PERMISSION = 33;

    private void toggleResetNotifications() {
        if (ResetNotifications.enabled(this)) {
            ResetNotifications.setEnabled(this, false);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, RESET_PERMISSION);
            return;
        } else {
            ResetNotifications.setEnabled(this, true);
            if (!ResetNotifications.allowed(this)) status.setText(R.string.reset_blocked);
        }
        showActions();
    }

    private void toggleThresholdNotifications() {
        if (ThresholdNotifications.enabled(this)) {
            ThresholdNotifications.setEnabled(this, false);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, THRESHOLD_PERMISSION);
            return;
        } else {
            enableThresholdNotifications();
        }
        showActions();
    }

    private void enableThresholdNotifications() {
        ThresholdNotifications.setEnabled(this, true);
        if (!ThresholdNotifications.allowed(this)) status.setText(R.string.reset_blocked);
        else RefreshJob.request(this, true);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != RESET_PERMISSION && code != THRESHOLD_PERMISSION) return;
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        if (code == RESET_PERMISSION) ResetNotifications.setEnabled(this, granted);
        else if (granted) enableThresholdNotifications();
        if (!granted) status.setText(R.string.reset_blocked);
        if (!accountBusy()) showActions();
    }

    private void pin(Class<?> widget) {
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        ComponentName provider = new ComponentName(this, widget);
        if (!manager.isRequestPinAppWidgetSupported() || !manager.requestPinAppWidget(provider, null, null)) {
            status.setText(R.string.pin_widget_help);
        }
    }

    private void refresh() {
        RefreshJob.request(this, true);
    }

    final void reconnectFromCodexWidget() {
        if (activeProvider == AgentProvider.CODEX && QuotaState.load(this).reconnectRequired) signIn();
    }

    private boolean canOfferManualReconnect(QuotaState state) {
        if (!state.canRefresh() || !state.failed || RefreshJob.refreshing) return false;
        ConnectivityManager manager = getSystemService(ConnectivityManager.class);
        if (manager == null) return false;
        NetworkCapabilities active = manager.getNetworkCapabilities(manager.getActiveNetwork());
        return active != null && active.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private void reconnectAfterRefreshFailure() {
        if (accountBusy()) return;
        // A fetch failure is not proof of revocation; recheck conditions and open the usual
        // device-code flow only when the user explicitly chooses this recovery option.
        if (canOfferManualReconnect(QuotaState.load(this))) signIn();
        else showActions();
    }

    private void signIn() {
        if (!accountBusy()) login.start(this);
    }

    private void renderLogin(CodexSignIn.State state) {
        if (isDestroyed()) return;
        showQuotas();
        if (state == null) {
            showActions();
            status.setText("");
            return;
        }
        actions.removeAllViews();
        if (state.phase == CodexSignIn.Phase.WAITING) {
            showDeviceCode(Uri.parse(state.url), state.code, state.reconnect);
            return;
        }
        if (state.phase == CodexSignIn.Phase.VERIFYING || state.phase == CodexSignIn.Phase.READING) {
            showLoginSpinner();
        }
        if (state.phase == CodexSignIn.Phase.FINISHED) {
            button(getString(R.string.login_ui_back), QuotasActionButton.Kind.PRIMARY, login::leave);
            if (state.report != null) {
                button(getString(R.string.codex_login_details), QuotasActionButton.Kind.QUIET,
                        () -> new AlertDialog.Builder(this).setTitle(R.string.codex_login_details)
                                .setMessage(CodexSignIn.report(this, state))
                                .setNeutralButton(R.string.diagnostic_safe_share,
                                        (dialog, which) -> previewSafeDiagnostic(state))
                                .setPositiveButton(R.string.diagnostic_close, null).show());
            }
        } else if (state.phase != CodexSignIn.Phase.READING) {
            button(getString(R.string.login_ui_cancel), login::leave);
        }
        status.setText(state.message);
    }

    private void showLoginSpinner() {
        ProgressBar spinner = new ProgressBar(this);
        spinner.setIndeterminate(true);
        spinner.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(32), dp(32));
        params.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        actions.addView(spinner, 0, params);
    }

    private void previewSafeDiagnostic(CodexSignIn.State state) {
        String summary = CodexSignIn.safeShareSummary(this, state);
        new AlertDialog.Builder(this).setTitle(R.string.diagnostic_safe_share)
                .setMessage(summary)
                .setNegativeButton(R.string.login_ui_cancel, null)
                .setPositiveButton(R.string.diagnostic_choose_recipient, (dialog, which) -> {
                    Intent send = new Intent(Intent.ACTION_SEND)
                            .setType("text/plain").putExtra(Intent.EXTRA_TEXT, summary);
                    startActivity(Intent.createChooser(send, getString(R.string.diagnostic_choose_recipient)));
                }).show();
    }

    private void showDeviceCode(Uri uri, String code, boolean reconnect) {
        actions.removeAllViews();
        TextView codeLabel = label(code, 27, getColor(R.color.text_primary));
        codeLabel.setTextDirection(View.TEXT_DIRECTION_LTR);
        codeLabel.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        codeLabel.setPadding(0, dp(14), 0, dp(8));
        codeLabel.setOnLongClickListener(view -> {
            copyDeviceCode(code);
            return true;
        });
        codeLabel.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View view, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(view, info);
                AccessibilityNodeInfo.AccessibilityAction longClick =
                        AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK;
                info.removeAction(longClick);
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                        longClick.getId(), getString(R.string.codex_copy_device_code)));
            }
        });
        actions.addView(codeLabel);
        button(getString(R.string.codex_open_partial), QuotasActionButton.Kind.PRIMARY,
                () -> openDevicePage(uri));
        button(getString(R.string.codex_copy_device_code), () -> copyDeviceCode(code));
        button(getString(R.string.login_ui_cancel), login::leave);
        String instructions = getString(R.string.codex_device_code_instructions);
        if (reconnect) instructions += "\n\n" + getString(R.string.codex_reconnect_history_notice);
        status.setText(instructions);
    }

    private void openDevicePage(Uri uri) {
        Intent browser = new Intent(Intent.ACTION_VIEW, uri);
        scroll.scrollTo(0, 0);
        // Custom Tabs intent contract. Other browsers can ignore these hints.
        Bundle options = new Bundle();
        options.putBinder("android.support.customtabs.extra.SESSION", null);
        options.putInt("androidx.browser.customtabs.extra.INITIAL_ACTIVITY_HEIGHT_PX",
                Math.max(1, scroll.getHeight() / 2));
        browser.putExtras(options);
        try {
            startActivity(browser);
            login.browserOpened();
        } catch (android.content.ActivityNotFoundException e) {
            status.setText(R.string.codex_browser_unavailable);
        }
    }

    private void copyDeviceCode(String code) {
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        if (clipboard == null) return;
        ClipData clip = ClipData.newPlainText(getString(R.string.codex_device_code_clip_label),
                CodexLoginProtocol.clipboardText(code));
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
        clip.getDescription().setExtras(extras);
        clipboard.setPrimaryClip(clip);
        Toast.makeText(this, R.string.codex_device_code_copied, Toast.LENGTH_SHORT).show();
    }

    private void signOut() {
        if (accountBusy()) return;
        actions.removeAllViews();
        status.setText(getString(R.string.login_ui_signing_out));
        int action = ++accountAction;
        signingOut = true;
        // Hide local readings before waiting for a refresh or a provider RPC.
        QuotaState.clear(this);
        showQuotas();
        renderAccountWidgets();
        accountTask = RefreshJob.ACCOUNT_WORKER.submit(() -> {
            boolean providerAcknowledged = false;
            boolean localRemoved = false;
            boolean interrupted = false;
            CodexClient client = null;
            try {
                ConnectivityManager network = getSystemService(ConnectivityManager.class);
                NetworkCapabilities active = network == null ? null
                        : network.getNetworkCapabilities(network.getActiveNetwork());
                if (active != null && active.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                    client = CodexClient.open(this);
                    client.request("account/logout", new JSONObject());
                    providerAcknowledged = true;
                }
            } catch (Exception e) {
                interrupted = e instanceof InterruptedException;
            }
            try {
                if (client != null) {
                    client.close();
                    client.awaitStopped();
                }
                CodexClient.removeLocalSession(this);
                localRemoved = true;
            } catch (Exception e) {
                interrupted |= e instanceof InterruptedException;
            } finally {
                // Invalidate local quota readings even when the provider is unreachable.
                QuotaState.clear(this);
                complete(action, getString(!localRemoved ? R.string.login_ui_signout_failed
                        : providerAcknowledged ? R.string.login_ui_signed_out
                        : R.string.login_ui_signed_out_local_only));
                if (interrupted) Thread.currentThread().interrupt();
            }
        });
    }

    private void complete(int action, String message) {
        runOnUiThread(() -> {
            if (isDestroyed() || accountAction != action) return;
            signingOut = false;
            accountTask = null;
            activeProvider = appProvider();
            showQuotas();
            showActions();
            status.setText(message);
        });
        renderAccountWidgets();
    }

    private void renderAccountWidgets() {
        // A widget rendering problem must not block the account action.
        try {
            QuotaWidget.render(this);
        } catch (RuntimeException e) {
            android.util.Log.w("Quotas", "Widget refresh failed after account action");
        }
    }

    private TextView label(String content, int size, int color) {
        TextView view = new TextView(this);
        view.setText(content);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(inter);
        return view;
    }

    private void button(String text, Runnable click) {
        button(text, QuotasActionButton.Kind.SECONDARY, click);
    }

    private void button(String text, QuotasActionButton.Kind kind, Runnable click) {
        appendAction(actionButton(text, kind, click));
    }

    private Button actionButton(String text, QuotasActionButton.Kind kind, Runnable click) {
        Button button = new Button(this, null, 0);
        button.setText(text);
        QuotasActionButton.style(button, inter, kind);
        button.setMinHeight(dp(48));
        button.setOnClickListener(view -> click.run());
        return button;
    }

    private void addConnectedShortcuts(Runnable openHistory) {
        android.content.res.Configuration config = getResources().getConfiguration();
        if (config.screenWidthDp < 400 || config.fontScale > 1.15f) {
            button(getString(R.string.history_title), openHistory);
            button(getString(R.string.add_widget), () -> pin(QuotaWidget.class));
            return;
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(actionButton(getString(R.string.history_title),
                QuotasActionButton.Kind.SECONDARY, openHistory),
                new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout.LayoutParams pinParams = new LinearLayout.LayoutParams(0, -1, 1);
        pinParams.setMarginStart(getResources().getDimensionPixelSize(R.dimen.space_sm));
        row.addView(actionButton(getString(R.string.add_widget),
                QuotasActionButton.Kind.SECONDARY, () -> pin(QuotaWidget.class)), pinParams);
        appendAction(row);
    }

    private void appendAction(View button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = getResources().getDimensionPixelSize(R.dimen.space_sm);
        actions.addView(button, params);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override public void onDestroy() {
        if (whatsNewDialog != null) whatsNewDialog.dismiss();
        if (providerDialog != null) providerDialog.dismiss();
        prefs.unregisterOnSharedPreferenceChangeListener(preferenceListener);
        copilotPrefs.unregisterOnSharedPreferenceChangeListener(copilotListener);
        // Logout must finish on the shared worker after rotation or leaving the activity.
        super.onDestroy();
    }
}
