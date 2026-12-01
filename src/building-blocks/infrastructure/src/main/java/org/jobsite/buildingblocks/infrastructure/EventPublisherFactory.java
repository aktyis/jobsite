package org.jobsite.buildingblocks.infrastructure;

import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.OutboxStore;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.messaging.ExecutionScope;
import org.jobsite.buildingblocks.infrastructure.messaging.MessagingSignals;
import org.jobsite.buildingblocks.infrastructure.messaging.OutboxEventPublisher;

/**
 * Hands each module its outbox {@link EventPublisher} (Foundations §5.7, §5.8); used by {@code
 * <Pkg>ModuleConfiguration} to build {@code <Pkg>Dependencies}.
 */
public final class EventPublisherFactory {

  private final OutboxStore store;
  private final ExecutionScope scope;
  private final Clock clock;
  private final IdGenerator ids;
  private final MessagingSignals signals;
  private final Map<ModuleId, EventPublisher> publishers = new ConcurrentHashMap<>();

  /** Creates the factory. */
  public EventPublisherFactory(
      OutboxStore store,
      ExecutionScope scope,
      Clock clock,
      IdGenerator ids,
      MessagingSignals signals) {
    this.store = Objects.requireNonNull(store, "store");
    this.scope = Objects.requireNonNull(scope, "scope");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.signals = Objects.requireNonNull(signals, "signals");
  }

  /** The publisher writing to {@code module}'s outbox. */
  public EventPublisher forModule(ModuleId module) {
    Objects.requireNonNull(module, "module");
    return publishers.computeIfAbsent(
        module, m -> new OutboxEventPublisher(m, store, scope, clock, ids, signals));
  }
}
