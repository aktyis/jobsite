package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.application.internal.HandlerRegistry;
import org.jobsite.buildingblocks.application.messaging.EventTypeRegistry;
import org.jobsite.buildingblocks.application.messaging.Subscription;
import org.jobsite.buildingblocks.application.messaging.SubscriptionRegistry;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;

/**
 * {@link SubscriptionRegistry} and {@link EventTypeRegistry} built from the integration-event
 * handlers of all HandlerSets (Foundations §5.7). An event type is known here exactly when some
 * handler subscribes to it (A14: the handler's {@code eventType()} deserializes the payload).
 */
public final class KernelSubscriptionRegistry implements SubscriptionRegistry, EventTypeRegistry {

  private final HandlerRegistryProvider handlers;

  /** Reads the handler registry lazily. */
  public KernelSubscriptionRegistry(HandlerRegistryProvider handlers) {
    this.handlers = Objects.requireNonNull(handlers, "handlers");
  }

  @Override
  public List<Subscription> subscribersOf(String eventType) {
    return handlers.registry().subscriptions(eventType).stream()
        .map(r -> new Subscription(r.module(), r.handler().name(), r.eventType()))
        .toList();
  }

  @Override
  public Class<? extends IntegrationEvent> resolve(String eventType, int version) {
    List<HandlerRegistry.EventRoute> routes = handlers.registry().subscriptions(eventType);
    if (routes.isEmpty()) {
      throw new IllegalStateException("unknown event type " + eventType + " v" + version);
    }
    return routes.get(0).handler().eventType();
  }

  /** The event types that have at least one subscriber. */
  public Set<String> subscribedEventTypes() {
    Set<String> types = new LinkedHashSet<>();
    handlers.registry().allSubscriptions().forEach(r -> types.add(r.eventType()));
    return types;
  }
}
