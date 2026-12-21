package org.jobsite.buildingblocks.infrastructure.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stage 1 of delivery (Foundations §6.2 item 4): polls each module's outbox, hands PENDING rows in
 * position order to the {@link MessageTransport} and marks them PUBLISHED once every subscriber
 * inbox has them (K-52, K-53). Rows without subscribers are marked PUBLISHED (K-54). A failed
 * delivery increments {@code attempts} and sets {@code next_attempt_at} by {@link Backoff}; later
 * rows of the same aggregate stay back because only the head PENDING row of an aggregate is ever
 * fetched.
 *
 * <p>Connection budget (§L P1-REV-POOL): a round claims its batch in one short transaction ({@code
 * FOR UPDATE SKIP LOCKED}, then a lease of {@link #LEASE} in {@code next_attempt_at}) and commits
 * it; delivery and marking then run in their own short transactions. The relay thread never holds a
 * connection while it waits for a second one. If the process dies mid-batch, the lease expires and
 * the rows are delivered again (the inboxes dedupe).
 */
public final class OutboxRelay implements SmartLifecycle {

  /** How long a claimed batch is invisible to other relay rounds. */
  static final Duration LEASE = Duration.ofMinutes(2);

  /**
   * {@code publishUnrouted} runs at most this often per module (review N3). Measured on a monotonic
   * ticker, not the business clock: a test clock that stands still must not stop it (§Q
   * P3-KERNEL-UNROUTED-TICKER).
   */
  static final Duration UNROUTED_INTERVAL = Duration.ofSeconds(1);

  /** Stops after the web server (graceful shutdown drains requests first, review N5). */
  static final int PHASE = SmartLifecycle.DEFAULT_PHASE - 4096;

  private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

  private final JdbcOutboxStore store;
  private final MessageTransport transport;
  private final TransactionTemplate claim;
  private final Clock clock;
  private final int batchSize;
  private final ModulePollers pollers;
  private final MessagingSignals signals;
  private final LongSupplier nanoTicker;
  private final Map<ModuleId, Long> lastUnrouted = new ConcurrentHashMap<>();

  /** Creates the relay over the given modules (started with the application context). */
  public OutboxRelay(
      List<ModuleId> modules,
      JdbcOutboxStore store,
      MessageTransport transport,
      PlatformTransactionManager transactions,
      Clock clock,
      MessagingProperties properties,
      MessagingSignals signals,
      RoundLimiter limiter) {
    this(
        modules,
        store,
        transport,
        transactions,
        clock,
        properties,
        signals,
        limiter,
        System::nanoTime);
  }

  /**
   * Creates the relay with an explicit monotonic ticker (nanoseconds) for the {@code
   * publishUnrouted} throttle.
   */
  OutboxRelay(
      List<ModuleId> modules,
      JdbcOutboxStore store,
      MessageTransport transport,
      PlatformTransactionManager transactions,
      Clock clock,
      MessagingProperties properties,
      MessagingSignals signals,
      RoundLimiter limiter,
      LongSupplier nanoTicker) {
    this.nanoTicker = Objects.requireNonNull(nanoTicker, "nanoTicker");
    this.store = Objects.requireNonNull(store, "store");
    this.transport = Objects.requireNonNull(transport, "transport");
    this.claim = new TransactionTemplate(transactions);
    this.clock = Objects.requireNonNull(clock, "clock");
    this.batchSize = properties.batchSize();
    this.signals = Objects.requireNonNull(signals, "signals");
    this.pollers =
        new ModulePollers(
            "outbox-relay", modules, properties.relayPollInterval(), limiter, this::relayRound);
  }

  /** One round for a module; {@code true} if rows were handled. */
  boolean relayRound(ModuleId module) {
    List<OutboxRecord> batch =
        claim.execute(status -> {
          Instant now = clock.instant();
          long tick = nanoTicker.getAsLong();
          Long last = lastUnrouted.get(module);
          if (last == null || tick - last >= UNROUTED_INTERVAL.toNanos()) {
            store.publishUnrouted(module, now);
            lastUnrouted.put(module, tick);
          }
          List<OutboxRecord> claimed = store.fetchPending(module, batchSize);
          store.lease(
              module, claimed.stream().map(r -> r.envelope().eventId()).toList(), now.plus(LEASE));
          return claimed;
        });
    if (batch == null || batch.isEmpty()) {
      return false;
    }
    for (OutboxRecord record : batch) {
      deliver(module, record);
    }
    return true;
  }

  private void deliver(ModuleId module, OutboxRecord record) {
    try {
      transport.deliver(module, record);
      store.markPublished(module, record.envelope().eventId(), clock.instant());
    } catch (RuntimeException | LinkageError | AssertionError | StackOverflowError e) {
      int attempt = record.attempts() + 1;
      log.warn(
          "Delivery of {} event {} ({}) failed, attempt {}; retrying in {}",
          module,
          record.envelope().eventId(),
          record.envelope().eventType(),
          attempt,
          Backoff.after(attempt),
          e);
      store.markFailed(
          module,
          record.envelope().eventId(),
          Rows.describe(e),
          clock.instant().plus(Backoff.after(attempt)));
    }
  }

  @Override
  public void start() {
    signals.onOutboxCommitted(pollers::wake);
    pollers.start();
  }

  @Override
  public void stop() {
    pollers.stop();
  }

  @Override
  public boolean isRunning() {
    return pollers.isRunning();
  }

  @Override
  public int getPhase() {
    return PHASE;
  }
}
