package fr.widget.quotas;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.PersistableBundle;
import android.util.SparseArray;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public final class RefreshJob extends JobService {
    static final ExecutorService ACCOUNT_WORKER = Executors.newSingleThreadExecutor();
    private static final int IMMEDIATE_JOB = 24;
    private static final int PERIODIC_JOB = 25;
    private static final String MANUAL = "manual";
    static volatile boolean refreshing;
    static final RefreshCompletion COMPLETIONS = new RefreshCompletion();

    private final SparseArray<Run> running = new SparseArray<>();

    static synchronized void request(Context context, boolean manual) {
        if (!manual && (SettingsPreferences.refreshMinutes(context) == 0
                || !QuotaState.shouldRefreshAutomatically(context))) return;
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        JobInfo pending = scheduler.getPendingJob(IMMEDIATE_JOB);
        RefreshDispatch.Result result = RefreshDispatch.request(refreshing, pending != null,
                pending != null && pending.getExtras().getBoolean(MANUAL),
                manual && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                expedited -> scheduleImmediate(context, scheduler, manual, expedited));
        if (!manual) return;
        int feedback;
        switch (result) {
            case IN_PROGRESS:
            case MANUAL_PENDING: feedback = R.string.codex_refresh_already_requested; break;
            case AUTOMATIC_PENDING: feedback = R.string.codex_refresh_auto_pending; break;
            case REJECTED: feedback = R.string.codex_refresh_not_scheduled; break;
            default: feedback = R.string.refresh_requested;
        }
        Toast.makeText(context, feedback, Toast.LENGTH_SHORT).show();
    }

    private static boolean scheduleImmediate(Context context, JobScheduler scheduler,
                                             boolean manual, boolean expedited) {
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean(MANUAL, manual);
        JobInfo.Builder job = job(context, IMMEDIATE_JOB).setExtras(extras);
        if (expedited) job.setExpedited(true);
        return scheduler.schedule(job.build()) == JobScheduler.RESULT_SUCCESS;
    }

    static synchronized void updatePeriodic(Context context, boolean needed) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        JobInfo existing = scheduler.getPendingJob(PERIODIC_JOB);
        int minutes = SettingsPreferences.refreshMinutes(context);
        needed = needed && minutes != 0;
        long period = TimeUnit.MINUTES.toMillis(minutes);
        if (needed && (existing == null || existing.getRequiredNetwork() != null
                || existing.getIntervalMillis() != period)) {
            scheduler.schedule(job(context, PERIODIC_JOB).setPeriodic(period).setPersisted(true).build());
        } else if (!needed && existing != null) {
            scheduler.cancel(PERIODIC_JOB);
        }
    }

    private static JobInfo.Builder job(Context context, int id) {
        // Also let the periodic job update cache labels when the device is offline.
        return new JobInfo.Builder(id, new ComponentName(context, RefreshJob.class));
    }

    @Override public boolean onStartJob(JobParameters params) {
        int id = params.getJobId();
        Run run = new Run();
        running.put(id, run);
        run.task = ACCOUNT_WORKER.submit(() -> {
            try {
                refresh(id == PERIODIC_JOB, params.getExtras().getBoolean(MANUAL));
            } finally {
                getMainExecutor().execute(() -> {
                    if (running.get(id) == run) {
                        jobFinished(params, false);
                        running.remove(id);
                    }
                    // Preferences may not notify on equal consecutive results. Always repaint the app.
                    COMPLETIONS.publish();
                });
            }
        });
        return true;
    }

    private void refresh(boolean periodic, boolean manual) {
        CodexRpcBudget budget = manual ? CodexRpcBudget.manualRefresh() : null;
        QuotaState state = QuotaState.load(this);
        if (!state.canRefresh() || (!manual && SettingsPreferences.refreshMinutes(this) == 0) || (periodic && !QuotaWidget.hasCodexWidgets(this))
                || (!manual && !QuotaState.shouldRefreshAutomatically(this))) {
            if (periodic) QuotaWidget.render(this);
            return;
        }

        ConnectivityManager network = getSystemService(ConnectivityManager.class);
        NetworkCapabilities capabilities = network.getNetworkCapabilities(network.getActiveNetwork());
        if (capabilities == null || !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            if (manual) QuotaState.markFailed(this, QuotaSnapshot.FailureReason.OFFLINE);
            QuotaWidget.render(this);
            return;
        }

        refreshing = true;
        try {
            QuotaState.markAttempted(this);
            QuotaWidget.render(this);
            readAndSave(state, budget);
        } finally {
            refreshing = false;
            QuotaWidget.render(this);
        }
    }

    private void readAndSave(QuotaState state, CodexRpcBudget budget) {
        try (CodexClient client = CodexClient.open(this, budget)) {
            CodexSession.Reading result = CodexSession.readWithRecovery(
                    refresh -> CodexQuotaSource.account(client, refresh), () -> CodexQuotaSource.read(client));
            refreshing = false;
            if (result == null) QuotaState.requireReconnect(this);
            else {
                boolean sameReadingScope = QuotaState.saveRefresh(this, result.usage, result.scope, result.archiveScope);
                try {
                    if (sameReadingScope) ResetNotifications.afterSuccessfulRefresh(this, state, QuotaState.load(this));
                } catch (RuntimeException e) {
                    android.util.Log.w("Quotas", "Reset notification unavailable");
                }
            }
        } catch (CodexSession.Unauthorized e) {
            QuotaState.requireReconnect(this);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            refreshing = false;
            QuotaState.markFailed(this, QuotaSnapshot.FailureReason.fromException(e));
        }
    }

    @Override public boolean onStopJob(JobParameters params) {
        int id = params.getJobId();
        Run run = running.get(id);
        if (run != null) {
            running.remove(id);
            run.task.cancel(true);
        }
        return true;
    }

    private static final class Run {
        Future<?> task;
    }
}
