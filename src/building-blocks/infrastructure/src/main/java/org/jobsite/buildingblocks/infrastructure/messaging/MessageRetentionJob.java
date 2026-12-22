package org.jobsite.buildingblocks.infrastructure.messaging;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.InboxPayloadRetention;
import org.jobsite.buildingblocks.application.messaging.OutboxRetention;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

/**
 * Scheduled payload retention (questions.md P3-OUTBOX-PII, decided at G-W2). Every {@code
 * jobsite.messaging.retention.interval}, in each module schema:
 *
 * <ol>
 *   <li>{@link OutboxRetention}: deletes PUBLISHED outbox rows published before {@code now -
 *       outbox-days}; PENDING rows (new or failing) are never touched;
 *   <li>{@link InboxPayloadRetention}: scrubs the payload of PROCESSED and REJECTED inbox rows
 *       handled before {@code now - inbox-payload-days}; the row and its dedupe key stay, RECEIVED,
 *       FAILED and DEAD rows are never touched.
 * </ol>
 *
 * <p>{@code now} is the business {@link Clock}. Each batch is one auto-committed statement under a
 * {@link RoundLimiter} permit (one connection at a time, within the messaging connection budget, §L
 * P1-REV-POOL). A failing module or step is logged and does not stop the others; the next run
 * retries. A run stops after {@link #MAX_BATCHES_PER_RUN} batches per module and step.
 *
 * <p><b>Several instances</b> need no coordination: every instance runs the job, each batch claims
 * its rows with {@code FOR UPDATE SKIP LOCKED}, so concurrent runs work on disjoint rows, and both
 * statements are idempotent (a deleted or scrubbed row no longer matches). The cost of a second
 * instance is a few cheap index scans per interval.
 */
public final class MessageRetentionJob implements SmartLifecycle {

  private static final Logger log = LoggerFactory.getLogger(MessageRetentionJob.class);

  /** Upper bound of batches per module, step and run, so one run always ends. */
  static final int MAX_BATCHES_PER_RUN = 1000;

  /** One batched retention statement. */
  @FunctionalInterface
  interface Batch {
    /**
     * Deletes or scrubs up to {@code limit} rows of {@code module} older than {@code cutoff}.
     *
     * @return the number of rows affected
     */
    int apply(ModuleId module, Instant cutoff, Instant now, int limit);
  }

  /**
   * One retention step.
   *
   * @param name used in logs
   * @param cutoff from {@code now} to the cutoff instant
   * @param batch the statement
   */
  record Step(String name, UnaryOperator<Instant> cutoff, Batch batch) {

    /** Requires all parts. */
    Step {
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(cutoff, "cutoff");
      Objects.requireNonNull(batch, "batch");
    }
  }

  private final List<ModuleId> modules;
  private final List<Step> steps;
  private final Clock clock;
  private final long intervalMillis;
  private final int batchSize;
  private final RoundLimiter limiter;
  private ScheduledExecutorService executor;

  /** Creates the job over the given modules (started with the application context). */
  public MessageRetentionJob(
      List<ModuleId> modules,
      JdbcOutboxStore outbox,
      JdbcInboxStore inbox,
      Clock clock,
      MessageRetentionProperties properties,
      RoundLimiter limiter) {
    this(modules, steps(outbox, inbox, properties), clock, properties, limiter);
  }

  /** Creates the job with explicit steps. */
  MessageRetentionJob(
      List<ModuleId> modules,
      List<Step> steps,
      Clock clock,
      MessageRetentionProperties properties,
      RoundLimiter limiter) {
    this.modules = List.copyOf(modules);
    this.steps = List.copyOf(steps);
    this.clock = Objects.requireNonNull(clock, "clock");
    this.intervalMillis = properties.interval().toMillis();
    this.batchSize = properties.batchSize();
    this.limiter = Objects.requireNonNull(limiter, "limiter");
  }

  private static List<Step> steps(
      JdbcOutboxStore outbox, JdbcInboxStore inbox, MessageRetentionProperties properties) {
    Objects.requireNonNull(outbox, "outbox");
    Objects.requireNonNull(inbox, "inbox");
    OutboxRetention outboxRule = properties.outbox();
    InboxPayloadRetention inboxRule = properties.inboxPayload();
    return List.of(
        new Step(
            "PUBLISHED outbox rows deleted",
            outboxRule::cutoff,
            (module, cutoff, now, limit) -> outbox.deletePublishedBefore(module, cutoff, limit)),
        new Step(
            "inbox payloads scrubbed",
            inboxRule::cutoff,
            (module, cutoff, now, limit) -> inbox.scrubPayloadsBefore(module, cutoff, now, limit)));
  }

  /**
   * One retention run over every module and step.
   *
   * @return the number of rows deleted or scrubbed
   */
  public long runOnce() {
    Instant now = clock.instant();
    long total = 0;
    for (ModuleId module : modules) {
      for (Step step : steps) {
        try {
          total += run(module, step, now);
        } catch (InterruptedException ie) {
          Thread.currentThread().interrupt();
          return total;
        } catch (RuntimeException e) {
          log.warn(
              "Message retention ({}) for module {} failed; retrying at the next run",
              step.name(),
              module,
              e);
        }
      }
    }
    return total;
  }

  private long run(ModuleId module, Step step, Instant now) throws InterruptedException {
    Instant cutoff = step.cutoff().apply(now);
    long affected = 0;
    for (int batch = 0; batch < MAX_BATCHES_PER_RUN; batch++) {
      int n;
      limiter.acquire();
      try {
        n = step.batch().apply(module, cutoff, now, batchSize);
      } finally {
        limiter.release();
      }
      affected += n;
      if (n < batchSize) {
        break;
      }
    }
    if (affected > 0) {
      log.info(
          "Message retention: {} {} of module {} (cutoff {})",
          affected,
          step.name(),
          module,
          cutoff);
    }
    return affected;
  }

  @Override
  public synchronized void start() {
    if (executor != null) {
      return;
    }
    executor =
        Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("message-retention").daemon(true).factory());
    var unused =
        executor.scheduleWithFixedDelay(
            this::safeRun, intervalMillis, intervalMillis, TimeUnit.MILLISECONDS);
  }

  private void safeRun() {
    try {
      runOnce();
    } catch (RuntimeException e) { // never cancel the schedule
      log.warn("Message retention run failed", e);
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
        log.warn("Message retention thread did not stop within 5 s");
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
