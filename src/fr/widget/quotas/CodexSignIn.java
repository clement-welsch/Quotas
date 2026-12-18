package fr.widget.quotas;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.net.SocketTimeoutException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;

/** Owns a single device login for the app process, not for an Activity instance. */
final class CodexSignIn {
    enum Phase { STARTING, WAITING, VERIFYING, READING, FINISHED }

    static final class State {
        final Phase phase;
        final boolean reconnect;
        final String url;
        final String code;
        final String message;
        final String report;
        final Attempt attempt;

        State(Phase phase, boolean reconnect, String url, String code, String message, String report, Attempt attempt) {
            this.attempt = attempt;
            this.phase = phase;
            this.reconnect = reconnect;
            this.url = url;
            this.code = code;
            this.message = message;
            this.report = report;
        }
    }

    static final CodexSignIn INSTANCE = new CodexSignIn();
    private final Handler main = new Handler(Looper.getMainLooper());
    private State state;
    private int attemptCounter;
    private Attempt active;
    private Consumer<State> observer;

    private static final class Attempt {
        final Context app;
        final boolean reconnect;
        final int number;
        final String build;
        final LoginNetworkTrace network = new LoginNetworkTrace();
        volatile boolean codeReceived;
        volatile boolean browserOpened;
        volatile boolean foregroundReturned;
        volatile boolean engineConfirmed;
        volatile boolean accountRecognized;
        volatile CodexClient client;
        Future<?> future;
        boolean verified;

        Attempt(Context app, boolean reconnect, int number) {
            this.number = number;
            this.build = LoginStartup.diagnostic(app.getString(R.string.login_ui_build_unknown),
                    () -> buildLabel(app));
            this.app = app;
            this.reconnect = reconnect;
        }
    }

    private CodexSignIn() {}

    // Called on the Android main thread; worker updates are marshalled back with their attempt.
    void attach(Consumer<State> consumer) {
        observer = consumer;
        consumer.accept(state);
    }

    void detach(Consumer<State> consumer) {
        if (observer == consumer) {
            if (state != null && state.phase == Phase.WAITING) state.attempt.network.record(LoginNetworkTrace.Event.STOP);
            observer = null;
        }
    }

    synchronized boolean hasScreen() {
        return state != null;
    }

    private static String buildLabel(Context app) {
        try (java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(
                app.getAssets().open("quotas-test-build.txt"), java.nio.charset.StandardCharsets.UTF_8))) {
            String value = reader.readLine();
            if (value != null && value.matches("[0-9]+\\.[0-9]+\\.[0-9]+ / [0-9a-f]{12} / [0-9]{8}T[0-9]{9}")) {
                return value;
            }
        } catch (java.io.IOException ignored) {
            // The test build marker is intentionally absent from regular release APKs.
        }
        try {
            return app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
            return app.getString(R.string.login_ui_build_unknown);
        }
    }

    synchronized void browserOpened() {
        if (state != null && active == state.attempt && state.phase == Phase.WAITING) {
            state.attempt.network.record(LoginNetworkTrace.Event.BROWSER);
            state.attempt.browserOpened = true;
        }
    }

    synchronized void returnedToForeground() {
        if (state == null || !state.attempt.browserOpened || state.attempt.foregroundReturned) return;
        state.attempt.network.record(LoginNetworkTrace.Event.RESUME);
        state.attempt.foregroundReturned = true;
        if (state.phase != Phase.WAITING) show(state);
    }

    // Only fixed checkpoints and a build marker, never auth payloads or account data.
    static String report(Context context, State state) {
        Attempt a = state.attempt;
        String details = state.report == null ? context.getString(R.string.login_ui_no_session) : state.report;
        return LoginStartup.diagnostic(details, () -> context.getString(
                R.string.login_ui_report_header, a.build, a.number,
                yesNo(context, a.codeReceived), yesNo(context, a.browserOpened),
                yesNo(context, a.foregroundReturned), yesNo(context, a.engineConfirmed),
                yesNo(context, a.accountRecognized), details, a.network.report()));
    }

    // Do not pass State.report, browser URL, raw diagnostics or account data to the share formatter.
    static String safeShareSummary(Context context, State state) {
        Attempt a = state.attempt;
        LoginShareSummary.Language language = LoginShareSummary.Language.forTag(
                context.getString(R.string.diagnostic_share_locale));
        return LoginShareSummary.format(language, a.codeReceived, a.browserOpened,
                a.foregroundReturned, a.engineConfirmed, a.accountRecognized);
    }

    private static String yesNo(Context context, boolean value) {
        return context.getString(value ? R.string.login_ui_yes : R.string.login_ui_no);
    }

    synchronized void start(Context context) {
        if (state != null) return;
        Context app = context.getApplicationContext();
        Attempt attempt = new Attempt(app, QuotaState.load(app).reconnectRequired, ++attemptCounter);
        active = attempt;
        show(new State(Phase.STARTING, attempt.reconnect, null, null, attempt.app.getString(R.string.login_ui_starting), null, attempt));
        if (active != attempt) return;
        try {
            attempt.future = RefreshJob.ACCOUNT_WORKER.submit(() -> execute(attempt));
        } catch (RejectedExecutionException unavailable) {
            finish(attempt, app.getString(R.string.login_ui_unreachable),
                    app.getString(R.string.login_ui_no_session));
        }
    }

    synchronized void leave() {
        if (active != null && !active.verified) {
            if (active.future != null) active.future.cancel(true);
            active = null;
        }
        if (active == null) show(null);
    }

    private void show(State next) {
        state = next;
        if (observer != null) observer.accept(next);
    }

    private void progress(Attempt attempt, Phase phase, String url, String code, String message, String report) {
        main.post(() -> {
            synchronized (this) {
                if (active != attempt) return;
                if (phase == Phase.FINISHED) active = null;
                show(new State(phase, attempt.reconnect, url, code, message, report, attempt));
            }
        });
    }

    private void finish(Attempt attempt, String message, String report) {
        progress(attempt, Phase.FINISHED, null, null, message, report);
    }

    private static boolean definitelyOffline(Context app) {
        try {
            ConnectivityManager manager = app.getSystemService(ConnectivityManager.class);
            if (manager == null) return false;
            Network network = manager.getActiveNetwork();
            if (network == null) return LoginStartup.definitelyOffline(true, false, null);
            NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
            return LoginStartup.definitelyOffline(true, true, capabilities == null
                    ? null : capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET));
        } catch (RuntimeException unavailable) {
            // With unknown connection state, keep the normal engine path and its diagnostics.
            return false;
        }
    }

    private static String engineDiagnostic(Context app, CodexClient client, String fallback) {
        if (client == null) return fallback;
        return LoginStartup.diagnostic(fallback, () -> client.loginDiagnostic(app));
    }

    private void execute(Attempt attempt) {
        String checkpoint = attempt.app.getString(R.string.login_ui_unreachable);
        String report = attempt.app.getString(R.string.login_ui_no_session);
        if (definitelyOffline(attempt.app)) {
            finish(attempt, attempt.app.getString(R.string.login_ui_offline), report);
            return;
        }
        try (CodexClient client = CodexClient.open(attempt.app)) {
            attempt.client = client;
            checkpoint = attempt.app.getString(R.string.login_ui_request_communication);
            client.observeLoginNetwork(attempt.app, attempt.network);
            JSONObject challenge;
            try {
                challenge = client.request("account/login/start", new JSONObject().put("type", "chatgptDeviceCode"));
            } catch (SocketTimeoutException e) {
                finish(attempt, attempt.app.getString(R.string.login_ui_request_timeout), engineDiagnostic(attempt.app, client, report));
                return;
            } catch (CodexClient.RequestRefused e) {
                finish(attempt, attempt.app.getString(R.string.login_ui_request_refused), engineDiagnostic(attempt.app, client, report));
                return;
            } catch (org.json.JSONException e) {
                finish(attempt, attempt.app.getString(R.string.login_ui_request_unreadable), engineDiagnostic(attempt.app, client, report));
                return;
            }
            String url = challenge.optString("verificationUrl", "");
            String code = challenge.optString("userCode", "");
            String loginId = challenge.optString("loginId", "");
            if (!CodexLoginProtocol.officialPage(url) || code.isEmpty() || loginId.isEmpty()) {
                finish(attempt, attempt.app.getString(R.string.login_ui_invalid_code), engineDiagnostic(attempt.app, client, report));
                return;
            }
            attempt.codeReceived = true;
            progress(attempt, Phase.WAITING, url, code, attempt.app.getString(R.string.login_ui_awaiting), null);
            checkpoint = attempt.app.getString(R.string.login_ui_confirmation_failed);
            boolean recovered = false;
            try {
                JSONObject result = client.waitForLogin(loginId);
                attempt.network.record(result.optBoolean("success")
                        ? LoginNetworkTrace.Event.ENGINE_OK : LoginNetworkTrace.Event.ENGINE_FAILED);
                if (!result.optBoolean("success")) {
                    finish(attempt, CodexLoginMessages.failure(attempt.app, result.optString("category")),
                            engineDiagnostic(attempt.app, client, report));
                    return;
                }
                attempt.engineConfirmed = true;
            } catch (SocketTimeoutException e) {
                if (!CodexLoginProtocol.mayRecover(true, client.startedWithoutSession(), client.sessionWritten())) {
                    finish(attempt, attempt.app.getString(R.string.login_ui_confirm_timeout),
                            engineDiagnostic(attempt.app, client, report));
                    return;
                }
                // A fresh file alone is never authentication. Verify with a new official engine below.
                recovered = true;
            }
            report = engineDiagnostic(attempt.app, client, report);
            checkpoint = attempt.app.getString(R.string.login_ui_verification_failed);
            progress(attempt, Phase.VERIFYING, null, null, attempt.app.getString(R.string.login_ui_verifying), report);
            if (!recovered) {
                readAccountAndQuota(attempt, client, report);
                return;
            }
        } catch (InterruptedException cancelled) {
            Thread.currentThread().interrupt();
            return;
        } catch (Exception e) {
            CodexClient client = attempt.client;
            finish(attempt, checkpoint, engineDiagnostic(attempt.app, client, report));
            return;
        }
        // The first engine is closed before the recovery engine reads the newly persisted session.
        try (CodexClient fresh = CodexClient.open(attempt.app)) {
            attempt.client = fresh;
            readAccountAndQuota(attempt, fresh, report + "\n" + attempt.app.getString(R.string.login_ui_session_recheck));
        } catch (InterruptedException cancelled) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            finish(attempt, checkpoint, report);
        }
    }

    private void readAccountAndQuota(Attempt attempt, CodexClient client, String report) throws Exception {
        JSONObject account = CodexQuotaSource.account(client, false);
        if (!CodexSession.hasChatGptAccount(account)) {
            finish(attempt, attempt.app.getString(R.string.login_ui_unverified), report);
            return;
        }
        String scope = CodexSession.accountScope(account);
        synchronized (this) {
            if (active != attempt || Thread.currentThread().isInterrupted()) return;
            QuotaState.markConnected(attempt.app, scope);
            attempt.accountRecognized = true;
            attempt.verified = true;
            // No cancellation after the verified session is committed.
            main.post(() -> {
                synchronized (this) {
                    if (active == attempt) show(new State(Phase.READING, attempt.reconnect, null, null,
                            attempt.app.getString(R.string.login_ui_reading), report, attempt));
                }
            });
        }
        try {
            JSONObject quotas = CodexQuotaSource.read(client);
            synchronized (this) {
                if (active != attempt || Thread.currentThread().isInterrupted()) return;
                QuotaState.save(attempt.app, quotas, scope, CodexSession.archiveScope(account, quotas));
            }
            // The verified account and fresh quotas are now visible to the dashboard.
            main.post(() -> {
                synchronized (this) {
                    if (active != attempt) return;
                    active = null;
                    show(null);
                }
            });
        } catch (InterruptedException cancelled) {
            throw cancelled;
        } catch (Exception e) {
            synchronized (this) {
                if (active != attempt || Thread.currentThread().isInterrupted()) return;
                QuotaState.markFailed(attempt.app);
            }
            finish(attempt, attempt.app.getString(R.string.login_ui_read_failed), report + "\n" + attempt.app.getString(R.string.login_ui_report_quota_failed));
        } finally {
            try {
                QuotaWidget.render(attempt.app);
            } catch (RuntimeException ignored) {
                // A widget rendering problem must not hide the sign-in result.
            }
        }
    }
}
