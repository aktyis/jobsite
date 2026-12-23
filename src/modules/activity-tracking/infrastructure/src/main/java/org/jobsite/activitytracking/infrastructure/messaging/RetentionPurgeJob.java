package org.jobsite.activitytracking.infrastructure.messaging;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.activitytracking.application.process.RetentionPurgeProcess;

/**
 * One scheduled retention purge: only one node per tick (cluster lock), first marks orphaned {@code
 * RUNNING} runs as failed, then runs the purge and logs a failure. Never throws.
 */
public class RetentionPurgeJob {

  private static final System.Logger LOG = System.getLogger(RetentionPurgeJob.class.getName());

  private final RetentionPurgeProcess process;
  private final StalePurgeRunReconciler reconciler;
  private final ClusterLock lock;
  private final Clock clock;

  public RetentionPurgeJob(
      RetentionPurgeProcess process,
      StalePurgeRunReconciler reconciler,
      ClusterLock lock,
      Clock clock) {
    this.process = Objects.requireNonNull(process, "process");
    this.reconciler = Objects.requireNonNull(reconciler, "reconciler");
    this.lock = Objects.requireNonNull(lock, "lock");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** One tick; never throws. */
  public void tick() {
    try {
      boolean ran = lock.runExclusive(this::purge);
      if (!ran) {
        LOG.log(System.Logger.Level.INFO, "retention purge skipped: another node holds the lock");
      }
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.ERROR, "retention purge tick failed: " + ex.getClass().getName());
    }
  }

  private void purge() {
    int stale = reconciler.failStaleRuns();
    if (stale > 0) {
      LOG.log(System.Logger.Level.WARNING, "marked " + stale + " interrupted purge run(s) FAILED");
    }
    var result = process.run(clock.instant());
    if (result.isFailure()) {
      LOG.log(System.Logger.Level.ERROR, "retention purge failed code=" + result.error().code());
    }
  }
}
