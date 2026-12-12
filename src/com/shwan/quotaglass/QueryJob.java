package com.shwan.quotaglass;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.os.Handler;
import android.os.Looper;

import com.shwan.quotaglass.repository.QuotaRepository;

public final class QueryJob extends JobService {

    private static int workers;

    private Run active;

    private static final class Run {

        final JobParameters parameters;

        volatile boolean stopped;

        Run(JobParameters parameters) {
            this.parameters = parameters;
        }
    }

    static synchronized boolean running() {
        return workers > 0;
    }

    private static synchronized void workerCount(int delta) {
        workers += delta;
    }

    @Override
    public boolean onStartJob(JobParameters parameters) {
        final Run run = new Run(parameters);
        final long expected = parameters.getExtras().getLong(ScheduleReceiver.EXPECTED_ATTEMPT, -1);
        active = run;
        workerCount(1);
        new Thread(
                        () -> {
                            try {
                                // A stopped run waiting for a manual query must not start another
                                // request.
                                {
                                    if (!run.stopped && ScheduleReceiver.enabled(this)) {
                                        QuotaRepository.Receipt receipt =
                                                QueryClient.queryIf(
                                                        this,
                                                        false,
                                                        () ->
                                                                !run.stopped
                                                                        && ScheduleReceiver.enabled(
                                                                                this)
                                                                        && MonitorRuntime
                                                                                .scheduledQueryNeeded(
                                                                                        this,
                                                                                        expected));
                                        if (receipt != null
                                                && !run.stopped
                                                && ScheduleReceiver.enabled(this)
                                                && !MonitorRuntime.managed(this))
                                            QueryClient.feedback(this, receipt);
                                    }
                                }
                            } finally {
                                // Account publication locks are released before waiting for the
                                // short OEM window.
                                HyperOsShizuku.awaitPending();
                                new Handler(Looper.getMainLooper())
                                        .post(
                                                () -> {
                                                    try {
                                                        if (active == run && !run.stopped) {
                                                            active = null;
                                                            jobFinished(run.parameters, false);
                                                        }
                                                    } finally {
                                                        workerCount(-1);
                                                    }
                                                });
                            }
                        },
                        "quota-query")
                .start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters parameters) {
        Run run = active;
        if (run != null && run.parameters.getJobId() == parameters.getJobId()) {
            run.stopped = true;
            active = null;
        }
        // Retry when system/network/quota interruption occurs; explicit disabling cancels.
        return ScheduleReceiver.enabled(this);
    }
}
