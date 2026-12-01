package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.HandlerRegistry;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;

/**
 * The {@link HandlerRegistry} over every {@link HandlerSet} bean (Foundations §5.6). Built after
 * all singletons exist, so a handler set may depend (through adapters and another module's
 * contracts.api) on the buses without a bean cycle; duplicates still fail at startup (K-40).
 */
public final class HandlerRegistryProvider implements SmartInitializingSingleton {

  private final ObjectProvider<HandlerSet> handlerSets;
  private volatile HandlerRegistry registry;

  /** Collects the handler sets lazily. */
  public HandlerRegistryProvider(ObjectProvider<HandlerSet> handlerSets) {
    this.handlerSets = Objects.requireNonNull(handlerSets, "handlerSets");
  }

  /** Validates the handler sets at startup (K-40: duplicates throw IllegalStateException). */
  @Override
  public void afterSingletonsInstantiated() {
    registry();
  }

  /** The registry (built on first use). */
  public HandlerRegistry registry() {
    HandlerRegistry r = registry;
    if (r == null) {
      synchronized (this) {
        r = registry;
        if (r == null) {
          List<HandlerSet> sets = handlerSets.orderedStream().toList();
          r = HandlerRegistry.of(sets);
          registry = r;
        }
      }
    }
    return r;
  }
}
