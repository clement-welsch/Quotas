package fr.widget.quotas;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;
import java.util.concurrent.TimeUnit;

final class QuotaState {
    static final String CONNECTED = "connected";
    private static final String LAST_RESULT = "lastResult";
    static final String RECONNECT_REQUIRED = "reconnectRequired";
    private static final String ACCOUNT_SCOPE = "codexAccountScope";
    private static final String FAILED = "failed";
    private static final String FAILED_REASON = "failedReason";
    private static final String UPDATED_AT = "updatedAt";
    private static final String ATTEMPTED_AT = "attemptedAt";
    private static volatile HistorySession historySession = new HistorySession(null, "[]", false);
    static final String HISTORY_UPDATED = "historyRevision";
    private static final String ARCHIVE_SCOPE = "codexVerifiedArchiveScope";

    private static final class HistorySession {
        final String scope;
        final String samples;
        final boolean storageFailed;
        HistorySession(String scope, String samples, boolean storageFailed) {
            this.scope = scope;
            this.samples = samples;
            this.storageFailed = storageFailed;
        }
    }

    final List<QuotaMetric> windows;
    final boolean connected;
    final boolean failed;
    final QuotaSnapshot.FailureReason failedReason;
    final boolean reconnectRequired;
    final long updatedAt;

    private QuotaState(JSONObject data, boolean connected, boolean failed, boolean reconnectRequired,
                       long updatedAt, QuotaSnapshot.FailureReason failedReason) {
        windows = CodexQuotaParser.INSTANCE.read(data);
        this.connected = connected;
        this.failed = failed;
        this.failedReason = failedReason;
        this.reconnectRequired = reconnectRequired;
        this.updatedAt = updatedAt;
    }

    static boolean affectsReading(String key) {
        return key == null || LAST_RESULT.equals(key) || CONNECTED.equals(key)
                || UPDATED_AT.equals(key) || FAILED.equals(key) || FAILED_REASON.equals(key)
                || RECONNECT_REQUIRED.equals(key);
    }

    static SharedPreferences preferences(Context context) {
        SharedPreferences store = context.getSharedPreferences("widget", Context.MODE_PRIVATE);
        // Clean up earlier plaintext even if the user does not reconnect immediately.
        if (store.contains(QuotaHistoryStore.KEY)) store.edit().remove(QuotaHistoryStore.KEY).apply();
        return store;
    }

    static QuotaState load(Context context) {
        SharedPreferences store = preferences(context);
        JSONObject data;
        try {
            data = new JSONObject(store.getString(LAST_RESULT, "{}"));
        } catch (JSONException e) {
            data = new JSONObject();
        }
        return new QuotaState(data, store.getBoolean(CONNECTED, false),
                store.getBoolean(FAILED, false), store.getBoolean(RECONNECT_REQUIRED, false),
                store.getLong(UPDATED_AT, 0),
                QuotaSnapshot.FailureReason.persisted(store.getString(FAILED_REASON, null)));
    }

    static void markConnected(Context context, String newScope) {
        SharedPreferences store = preferences(context);
        SharedPreferences.Editor edit = store.edit().putBoolean(CONNECTED, true)
                .remove(RECONNECT_REQUIRED).remove(FAILED).remove(FAILED_REASON).remove(ATTEMPTED_AT)
                .remove(LAST_RESULT).remove(UPDATED_AT);
        // Old plaintext history has no authenticated storage provenance: discard, never import.
        historySession = new HistorySession(null, "[]", false);
        edit.remove(QuotaHistoryStore.KEY).remove(ARCHIVE_SCOPE).putString(ACCOUNT_SCOPE, newScope).apply();
        signalHistory(store);
    }

    static boolean shouldRefreshAutomatically(Context context) {
        SharedPreferences store = preferences(context);
        if (!store.getBoolean(CONNECTED, false) || store.getBoolean(RECONNECT_REQUIRED, false)) return false;
        long lastAttempt = store.getLong(ATTEMPTED_AT, store.getLong(UPDATED_AT, 0));
        long age = System.currentTimeMillis() - lastAttempt;
        int minutes = SettingsPreferences.refreshMinutes(context);
        return minutes != 0 && (age < 0 || age >= TimeUnit.MINUTES.toMillis(minutes));
    }

    static synchronized void markAttempted(Context context) {
        if (!load(context).canRefresh()) return;
        preferences(context).edit().putLong(ATTEMPTED_AT, System.currentTimeMillis()).apply();
    }

    static boolean save(Context context, JSONObject result, String scope, String archiveScope) throws JSONException {
        return save(context, result, scope, archiveScope, false);
    }

    static boolean saveRefresh(Context context, JSONObject result, String scope, String archiveScope) throws JSONException {
        return save(context, result, scope, archiveScope, true);
    }

    private static boolean save(Context context, JSONObject result, String scope, String archiveScope,
                                boolean refresh) throws JSONException {
        List<QuotaMetric> windows = CodexQuotaParser.INSTANCE.read(result);
        if (windows.isEmpty()) throw new JSONException("No usable Codex quota windows");
        JSONObject entry = CodexQuotaParser.codexLimit(result);
        JSONObject saved = new JSONObject();
        if (entry != null) {
            saved.put("rateLimits", new JSONObject()
                    .put("primary", entry.optJSONObject("primary"))
                    .put("secondary", entry.optJSONObject("secondary")));
        }
        long observed = System.currentTimeMillis();
        SharedPreferences store = preferences(context);
        String previous = store.getString(ACCOUNT_SCOPE, null);
        boolean sameScope = CodexSession.sameScope(previous, scope);
        // Never restore another account's archive, or any archive for an unknown account.
        HistorySession session = historySession;
        if (!CodexSession.sameScope(session.scope, archiveScope) || session.storageFailed) {
            session = openHistory(context, archiveScope);
        }
        if (session.scope != null && !session.storageFailed) {
            String history = QuotaHistoryStore.record(session.samples, windows, observed);
            try {
                CodexHistoryArchive.write(context, session.scope, history);
                session = new HistorySession(session.scope, history, false);
            } catch (Exception failure) {
                session = new HistorySession(session.scope, session.samples, true);
            }
        }
        synchronized (QuotaState.class) {
            // A refresh that was already running must not republish a signed-out account.
            if (refresh && !load(context).canRefresh()) return false;
            historySession = session;
            SharedPreferences.Editor edit = store.edit().putString(LAST_RESULT, saved.toString())
                    .remove(QuotaHistoryStore.KEY).putBoolean(CONNECTED, true)
                    .putBoolean(FAILED, false).remove(FAILED_REASON).putLong(UPDATED_AT, observed);
            if (scope != null) edit.putString(ACCOUNT_SCOPE, scope);
            else edit.remove(ACCOUNT_SCOPE);
            edit.putString(ARCHIVE_SCOPE, session.scope).apply();
            signalHistory(store);
            try {
                ThresholdNotifications.afterSuccessfulRead(context, windows, observed);
            } catch (RuntimeException e) {
                android.util.Log.w("Quotas", "Low quota notification unavailable");
            }
        }
        return sameScope;
    }

    private static HistorySession openHistory(Context context, String verifiedScope) {
        if (!CodexHistoryArchive.validScope(verifiedScope)) return new HistorySession(null, "[]", false);
        try {
            return new HistorySession(verifiedScope, CodexHistoryArchive.read(context, verifiedScope), false);
        } catch (Exception failure) {
            return new HistorySession(verifiedScope, "[]", true);
        }
    }

    private static void signalHistory(SharedPreferences store) {
        store.edit().putLong(HISTORY_UPDATED, store.getLong(HISTORY_UPDATED, 0) + 1).apply();
    }

    static String verifiedHistoryScope(Context context) {
        String scope = historySession.scope;
        return load(context).canRefresh()
                && CodexSession.sameScope(scope, preferences(context).getString(ARCHIVE_SCOPE, null)) ? scope : null;
    }

    static List<QuotaHistory.Sample> history(Context context, long now, long range) {
        return history(context, now, range, verifiedHistoryScope(context));
    }

    static List<QuotaHistory.Sample> history(Context context, long now, long range, String expectedScope) {
        HistorySession session = historySession;
        if (!CodexSession.sameScope(expectedScope, session.scope)
                || !CodexSession.sameScope(session.scope, verifiedHistoryScope(context))) {
            return java.util.Collections.emptyList();
        }
        return QuotaHistoryStore.load(session.samples, now, range);
    }

    static boolean historyStorageFailed(Context context) {
        return load(context).canRefresh() && historySession.storageFailed;
    }

    // Runs on the same account worker as login, logout and refresh.
    static boolean eraseHistory(Context context, String confirmedScope) {
        if (!CodexSession.sameScope(confirmedScope, verifiedHistoryScope(context))) return false;
        try {
            CodexHistoryArchive.erase(context, confirmedScope);
            historySession = new HistorySession(confirmedScope, "[]", false);
            signalHistory(preferences(context));
            return true;
        } catch (Exception failure) {
            historySession = new HistorySession(confirmedScope, "[]", true);
            signalHistory(preferences(context));
            return false;
        }
    }

    static synchronized void requireReconnect(Context context) {
        if (!load(context).canRefresh()) return;
        historySession = new HistorySession(null, "[]", false);
        preferences(context).edit().putBoolean(RECONNECT_REQUIRED, true)
                .remove(FAILED).remove(FAILED_REASON).apply();
    }

    boolean canRefresh() {
        return connected && !reconnectRequired;
    }

    static void markFailed(Context context) {
        markFailed(context, QuotaSnapshot.FailureReason.UNKNOWN);
    }

    static synchronized void markFailed(Context context, QuotaSnapshot.FailureReason reason) {
        if (!load(context).canRefresh()) return;
        preferences(context).edit().putBoolean(FAILED, true).putString(FAILED_REASON, reason.name()).apply();
    }

    static synchronized void clear(Context context) {
        historySession = new HistorySession(null, "[]", false);
        preferences(context).edit().clear().apply();
    }

    QuotaSnapshot snapshot(boolean refreshing) {
        return CodexSession.snapshot(windows, connected, reconnectRequired, refreshing, failed, updatedAt, failedReason);
    }
}
