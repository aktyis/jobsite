package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.internal.HandlerRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;

/**
 * The {@link HandlerRegistry} over every {@link HandlerSet} bean (Foundations §5.6). Built after
 * all singletons exist, so a handler set may depend (through adapters and another module's
 * contracts.api) on the buses without a bean cycle; duplicates still fail at startup (K-40).
 */
public final class HandlerRegistryProvider implements SmartInitializingSingleton {

  private final ObjectProvider<HandlerSet> handlerSets;
  private final Supplier<Set<ModuleId>> modulesWithSchema;
  private volatile HandlerRegistry registry;

  /**
   * Collects the handler sets lazily.
   *
   * @param modulesWithSchema the modules that have a {@code ModuleDescriptor} (schema, outbox,
   *     inbox)
   */
  public HandlerRegistryProvider(
      ObjectProvider<HandlerSet> handlerSets, Supplier<Set<ModuleId>> modulesWithSchema) {
    this.handlerSets = Objects.requireNonNull(handlerSets, "handlerSets");
    this.modulesWithSchema = Objects.requireNonNull(modulesWithSchema, "modulesWithSchema");
  }

  /**
   * Validates the handler sets at startup: duplicates (K-40) and, review arch S6, a HandlerSet
   * whose module has no {@code ModuleDescriptor} (its schema and inbox would never exist) throw
   * {@link IllegalStateException}.
   */
  @Override
  public void afterSingletonsInstantiated() {
    registry();
    Set<ModuleId> known = modulesWithSchema.get();
    for (HandlerSet set : handlerSets.orderedStream().toList()) {
      if (!known.contains(set.module())) {
        throw new IllegalStateException(
            "HandlerSet of module "
                + set.module()
                + " has no ModuleDescriptor; declare one in its ModuleConfiguration");
      }
    }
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
