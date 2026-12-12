package com.shwan.quotaglass;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;

import com.shwan.quotaglass.core.ClaudeReading;
import com.shwan.quotaglass.data.ClaudeWebParser;

/** One network-constrained recheck at a known exhausted-window reset. */
public final class ClaudeResetJob extends JobService {

    private Run active;

    private static final class Run {

        final JobParameters parameters;

        volatile boolean stopped;

        Run(JobParameters p) {
            parameters = p;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        ClaudeWebEnvironment.initialize();
        UiPreferences.load(this);
        CookieManager.getInstance();
    }

    @Override
    public boolean onStartJob(JobParameters parameters) {
        UiPreferences.load(this);
        final Run run = new Run(parameters);
        if (active != null) active.stopped = true;
        active = run;
        final long epoch = ClaudeMonitor.epoch();
        new Thread(
                        () -> {
                            String scope = "", key = null, org = null;
                            boolean retry = false;
                            long deadline = -1, priorDeadline = 0;
                            try {
                                scope = ClaudeMonitor.activeScope(this);
                                priorDeadline = ClaudeMonitor.activeDeadline(this);
                                try {
                                    org = ClaudeMonitor.activeOrg(this);
                                } catch (Exception credentialFailure) {
                                    if (!run.stopped
                                            && !scope.isEmpty()
                                            && ClaudeMonitor.current(epoch))
                                        ClaudeMonitor.failed(this, scope, true);
                                    throw credentialFailure;
                                }
                                key = ClaudeMonitor.cookie();
                                final String wanted = scope, session = key, organization = org;
                                if (!run.stopped
                                        && ClaudeMonitor.activeMatches(
                                                this, wanted, session, organization)) {
                                    ClaudeWebParser.Usage result =
                                            ClaudeWebParser.usage(
                                                    ClaudeWebTransport.usage(
                                                            organization, session));
                                    long at = System.currentTimeMillis();
                                    ClaudeReading reading =
                                            ClaudeReading.create(
                                                    "Claude",
                                                    result.five.used.isPresent()
                                                            ? result.five.used.getAsDouble()
                                                            : -1,
                                                    result.week.used.isPresent()
                                                            ? result.week.used.getAsDouble()
                                                            : -1,
                                                    result.five.resetMillis.isPresent()
                                                            ? result.five.resetMillis.getAsLong()
                                                            : 0,
                                                    result.week.resetMillis.isPresent()
                                                            ? result.week.resetMillis.getAsLong()
                                                            : 0,
                                                    at);
                                    if (reading == null)
                                        throw new IllegalArgumentException("no quota");
                                    ClaudeMonitor.Receipt receipt =
                                            ClaudeMonitor.observe(
                                                    this,
                                                    session,
                                                    organization,
                                                    reading,
                                                    epoch,
                                                    () ->
                                                            !run.stopped
                                                                    && ClaudeMonitor.activeMatches(
                                                                            this,
                                                                            wanted,
                                                                            session,
                                                                            organization),
                                                    true);
                                    if (receipt != null) deadline = receipt.deadline;
                                } else if (!run.stopped
                                        && session == null
                                        && !wanted.isEmpty()
                                        && ClaudeMonitor.current(epoch))
                                    ClaudeMonitor.failed(this, wanted, true);
                            } catch (Exception e) {
                                boolean auth =
                                        e instanceof ClaudeWebTransport.HttpStatus
                                                && (((ClaudeWebTransport.HttpStatus) e).code == 401
                                                        || ((ClaudeWebTransport.HttpStatus) e).code
                                                                == 403);
                                if (!run.stopped
                                        && ClaudeMonitor.current(epoch)
                                        && ClaudeMonitor.activeMatches(this, scope, key, org)) {
                                    ClaudeMonitor.failed(this, scope, auth);
                                    retry = !auth;
                                }
                            }
                            final boolean shouldRetry = retry;
                            final long next = deadline, prior = priorDeadline;
                            final String wanted = scope;
                            new Handler(Looper.getMainLooper())
                                    .post(
                                            () -> {
                                                if (active != run || run.stopped) return;
                                                active = null;
                                                jobFinished(run.parameters, shouldRetry);
                                                if (!shouldRetry && next >= 0)
                                                    ClaudeMonitor.execute(
                                                            () ->
                                                                    ClaudeMonitor.scheduleFor(
                                                                            this, wanted, next));
                                                else if (!shouldRetry
                                                        && !ClaudeMonitor.current(epoch))
                                                    ClaudeMonitor.execute(
                                                            () ->
                                                                    ClaudeMonitor
                                                                            .rescheduleSuperseded(
                                                                                    this, wanted,
                                                                                    prior));
                                            });
                        },
                        "claude-reset-query")
                .start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters parameters) {
        Run r = active;
        boolean current = r != null && r.parameters == parameters;
        if (current) {
            r.stopped = true;
            active = null;
        }
        return current && ClaudeMonitor.enabled(this) && !ClaudeMonitor.activeScope(this).isEmpty();
    }
}
