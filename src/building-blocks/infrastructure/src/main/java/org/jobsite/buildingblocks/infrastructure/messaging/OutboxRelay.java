package org.jobsite.buildingblocks.infrastructure.messaging;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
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
 * delivery increments {@code attempts}, sets {@code next_attempt_at} by {@link Backoff}, and holds
 * back later rows of the same aggregate until it succeeds.
 */
public final class OutboxRelay implements SmartLifecycle {

  private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

  private final JdbcOutboxStore store;
  private final MessageTransport transport;
  private final TransactionTemplate transaction;
  private final Clock clock;
  private final int batchSize;
  private final ModulePollers pollers;
  private final MessagingSignals signals;

  /** Creates the relay over the given modules (started with the application context). */
  public OutboxRelay(
      List<ModuleId> modules,
      JdbcOutboxStore store,
      MessageTransport transport,
      PlatformTransactionManager transactions,
      Clock clock,
      MessagingProperties properties,
      MessagingSignals signals) {
    this.store = Objects.requireNonNull(store, "store");
    this.transport = Objects.requireNonNull(transport, "transport");
    this.transaction = new TransactionTemplate(transactions);
    this.clock = Objects.requireNonNull(clock, "clock");
    this.batchSize = properties.batchSize();
    this.signals = Objects.requireNonNull(signals, "signals");
    this.pollers =
        new ModulePollers(
            "outbox-relay", modules, properties.relayPollInterval(), this::relayRound);
  }

  /** One round for a module; {@code true} if rows were handled. Public for tests and tooling. */
  public boolean relayRound(ModuleId module) {
    Integer handled =
        transaction.execute(status -> {
          store.publishUnrouted(module, clock.instant());
          List<OutboxRecord> batch = store.fetchPending(module, batchSize);
          Set<String> held = new HashSet<>();
          for (OutboxRecord record : batch) {
            String aggregate =
                record.envelope().aggregateType() + '\u0000' + record.envelope().aggregateId();
            if (held.contains(aggregate)) {
              continue;
            }
            try {
              transport.deliver(module, record);
              store.markPublished(module, record.envelope().eventId(), clock.instant());
            } catch (RuntimeException e) {
              held.add(aggregate);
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
          return batch.size();
        });
    return handled != null && handled > 0;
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
}
