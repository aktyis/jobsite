package org.jobsite.buildingblocks.infrastructure.messaging;

import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.OutboxStore;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.contracts.IntegrationEvents;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The {@link EventPublisher} of one module (Foundations §5.8, §6.2): builds the envelope (event id
 * from the {@link IdGenerator}, {@code occurredAt} from the {@link Clock}, type/version/aggregate
 * type from {@link IntegrationEventType}, aggregate id from the event, correlation and causation
 * from the message being handled) and appends it to the module's outbox in the current transaction.
 * After commit it signals the relay (it never delivers itself, §K P1-KRN-C4).
 *
 * <p>Throws {@link IllegalStateException} outside a command or event-handler transaction (K-43),
 * inside a query (K-42), or while a different module's message is being handled.
 */
public final class OutboxEventPublisher implements EventPublisher {

  private final ModuleId module;
  private final OutboxStore store;
  private final ExecutionScope scope;
  private final Clock clock;
  private final IdGenerator ids;
  private final MessagingSignals signals;

  /** The publisher of {@code module}. */
  public OutboxEventPublisher(
      ModuleId module,
      OutboxStore store,
      ExecutionScope scope,
      Clock clock,
      IdGenerator ids,
      MessagingSignals signals) {
    this.module = Objects.requireNonNull(module, "module");
    this.store = Objects.requireNonNull(store, "store");
    this.scope = Objects.requireNonNull(scope, "scope");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.signals = Objects.requireNonNull(signals, "signals");
  }

  @Override
  public void publish(IntegrationEvent event) {
    publishAll(List.of(Objects.requireNonNull(event, "event")));
  }

  @Override
  public void publishAll(Collection<? extends IntegrationEvent> events) {
    Objects.requireNonNull(events, "events");
    ExecutionScope.Frame frame = requirePublishingFrame();
    List<EventEnvelope<?>> envelopes = new java.util.ArrayList<>(events.size());
    events.forEach(e -> envelopes.add(envelope(frame, e)));
    envelopes.forEach(e -> store.append(module, e));
    if (!envelopes.isEmpty() && TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              signals.outboxCommitted(module);
            }
          });
    }
  }

  private ExecutionScope.Frame requirePublishingFrame() {
    ExecutionScope.Frame frame = scope.current();
    // K-42 first: a query without a transaction (P3-KERNEL-NONTX-QUERY) gets the query message
    if (frame != null && frame.kind() == ExecutionScope.Kind.QUERY) {
      throw new IllegalStateException(
          "EventPublisher of " + module + " used inside a query handler (K-42)");
    }
    if (frame == null || !TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException(
          "EventPublisher of "
              + module
              + " used outside a command or event-handler transaction (K-43)");
    }
    if (!frame.module().equals(module)) {
      throw new IllegalStateException(
          "EventPublisher of "
              + module
              + " used while handling a message of module "
              + frame.module());
    }
    return frame;
  }

  private EventEnvelope<?> envelope(ExecutionScope.Frame frame, IntegrationEvent event) {
    Objects.requireNonNull(event, "event");
    IntegrationEventType type = IntegrationEvents.typeOf(event.getClass());
    return new EventEnvelope<>(
        ids.newUuid(),
        type.name(),
        type.version(),
        clock.instant(),
        type.aggregateType(),
        event.aggregateId(),
        frame.context().correlationId(),
        frame.context().causationId(),
        event);
  }
}
