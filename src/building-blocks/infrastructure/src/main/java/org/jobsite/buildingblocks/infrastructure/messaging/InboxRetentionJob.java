package org.jobsite.buildingblocks.infrastructure.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.InboxRetention;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

/**
 * Scheduled inbox retention (questions.md §M G1-RET): every {@code kernel.inbox-retention-interval}
 * it deletes, in each module schema, the PROCESSED inbox rows processed before {@code now -
 * kernel.inbox-retention-days}. FAILED, REJECTED, DEAD and RECEIVED rows are never touched.
 *
 * <p>Each batch runs as one auto-committed statement under a {@link RoundLimiter} permit, so the
 * job uses at most one connection and respects the messaging connection budget (§L P1-REV-POOL). A
 * failing module is logged and does not stop the others; the next run retries.
 */
public final class InboxRetentionJob implements SmartLifecycle {

  private static final Logger log = LoggerFactory.getLogger(InboxRetentionJob.class);

  /** Upper bound of batches per module and run, so one run always ends. */
  static final int MAX_BATCHES_PER_RUN = 1000;

  private final List<ModuleId> modules;
  private final JdbcInboxStore store;
  private final Clock clock;
  private final InboxRetention retention;
  private final Duration interval;
  private final int batchSize;
  private final RoundLimiter limiter;
  private ScheduledExecutorService executor;

  /** Creates the job over the given modules (started with the application context). */
  public InboxRetentionJob(
      List<ModuleId> modules,
      JdbcInboxStore store,
      Clock clock,
      InboxRetentionProperties properties,
      RoundLimiter limiter) {
    this.modules = List.copyOf(modules);
    this.store = Objects.requireNonNull(store, "store");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.retention = properties.retention();
    this.interval = properties.inboxRetentionInterval();
    this.batchSize = properties.inboxRetentionBatchSize();
    this.limiter = Objects.requireNonNull(limiter, "limiter");
  }

  /**
   * One retention run over every module.
   *
   * @return the number of deleted rows
   */
  public long runOnce() {
    Instant cutoff = retention.cutoff(clock.instant());
    long total = 0;
    for (ModuleId module : modules) {
      try {
        total += purge(module, cutoff);
      } catch (InterruptedException ie) {
        Thread.currentThread().interrupt();
        return total;
      } catch (RuntimeException e) {
        log.warn("Inbox retention for module {} failed; retrying at the next run", module, e);
      }
    }
    return total;
  }

  private long purge(ModuleId module, Instant cutoff) throws InterruptedException {
    long deleted = 0;
    for (int batch = 0; batch < MAX_BATCHES_PER_RUN; batch++) {
      int n;
      limiter.acquire();
      try {
        n = store.deleteProcessedBefore(module, cutoff, batchSize);
      } finally {
        limiter.release();
      }
      deleted += n;
      if (n < batchSize) {
        break;
      }
    }
    if (deleted > 0) {
      log.info(
          "Inbox retention: deleted {} PROCESSED row(s) of module {} processed before {}",
          deleted,
          module,
          cutoff);
    }
    return deleted;
  }

  @Override
  public synchronized void start() {
    if (executor != null) {
      return;
    }
    executor =
        Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("inbox-retention").daemon(true).factory());
    executor.scheduleWithFixedDelay(
        this::safeRun, interval.toMillis(), interval.toMillis(), TimeUnit.MILLISECONDS);
  }

  private void safeRun() {
    try {
      runOnce();
    } catch (RuntimeException e) { // never cancel the schedule
      log.warn("Inbox retention run failed", e);
    }
  }

  @Override
  public synchronized void stop() {
    if (executor == null) {
      return;
    }
    executor.shutdownNow();
    try {
      if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
        log.warn("Inbox retention thread did not stop within 5 s");
      }
    } catch (InterruptedException ie) {
      Thread.currentThread().interrupt();
    }
    executor = null;
  }

  @Override
  public synchronized boolean isRunning() {
    return executor != null;
  }
}
