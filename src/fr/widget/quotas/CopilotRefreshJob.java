package fr.widget.quotas;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

import java.time.YearMonth;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.HashMap;
import java.util.Map;

public final class CopilotRefreshJob extends JobService {
    private static final int IMMEDIATE = 41;
    private static final int PERIODIC = 42;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private final Map<Integer, Run> running = new HashMap<>();

    private static JobInfo.Builder job(Context context, int id) {
        return new JobInfo.Builder(id, new ComponentName(context, CopilotRefreshJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
    }

    static boolean request(Context context) {
        if (!context.getResources().getBoolean(R.bool.multi_provider_enabled)
                || CopilotStore.account(context) == null) return false;
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        return scheduler.getPendingJob(IMMEDIATE) != null
                || scheduler.schedule(job(context, IMMEDIATE).build()) == JobScheduler.RESULT_SUCCESS;
    }

    static void updatePeriodic(Context context, boolean needed) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (!context.getResources().getBoolean(R.bool.multi_provider_enabled)) {
            scheduler.cancel(IMMEDIATE);
            scheduler.cancel(PERIODIC);
            return;
        }
        if (!needed) scheduler.cancel(PERIODIC);
        else if (scheduler.getPendingJob(PERIODIC) == null) {
            scheduler.schedule(job(context, PERIODIC).setPeriodic(30L * 60L * 1000L).setPersisted(true).build());
        }
    }

    static void disconnect(Context context) {
        CopilotStore.disconnect(context);
        context.getSystemService(JobScheduler.class).cancel(IMMEDIATE);
        updatePeriodic(context, false);
        CopilotWidget.render(context);
    }

    @Override public boolean onStartJob(JobParameters params) {
        if (!getResources().getBoolean(R.bool.multi_provider_enabled)) return false;
        int id = params.getJobId();
        String account = CopilotStore.account(this);
        if (account == null) return false;
        Run run = new Run();
        Run old = running.put(id, run);
        if (old != null) old.future.cancel(true);
        run.future = WORKER.submit(() -> {
            YearMonth month = CopilotUsage.currentMonth();
            try {
                String[] credentials = CopilotStore.credentials(account);
                Double amount = CopilotSource.read(credentials[0], credentials[1], month);
                if (!Thread.currentThread().isInterrupted()) CopilotStore.complete(this, account, month, amount, 0);
            } catch (CopilotSource.AccessDenied e) {
                if (!Thread.currentThread().isInterrupted()) CopilotStore.complete(this, account, month, null, 2);
            } catch (Exception e) {
                if (!Thread.currentThread().isInterrupted()) CopilotStore.complete(this, account, month, null, 1);
            } finally {
                getMainExecutor().execute(() -> {
                    if (running.remove(id, run)) {
                        CopilotWidget.render(this);
                        jobFinished(params, false);
                    }
                });
            }
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        Run run = running.remove(params.getJobId());
        if (run != null) run.future.cancel(true);
        return false;
    }
    private static final class Run { Future<?> future; }
}
