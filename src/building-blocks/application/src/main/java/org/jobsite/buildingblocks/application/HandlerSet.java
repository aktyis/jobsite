package org.jobsite.buildingblocks.application;

import java.util.List;
import java.util.Objects;

/**
 * Everything a module registers with the buses and the inbox (Foundations §5.5, §5.6). Built only
 * by {@code <Pkg>ApplicationModule.handlers(<Pkg>Dependencies)}; collected by the production buses
 * and by {@code InMemoryBus} in acceptance tests.
 *
 * @param module the owning module
 * @param commandHandlers command handlers (copied; {@code null} means none)
 * @param queryHandlers query handlers (copied; {@code null} means none)
 * @param eventHandlers integration-event handlers (copied; {@code null} means none)
 */
public record HandlerSet(
    ModuleId module,
    List<CommandHandler<?, ?>> commandHandlers,
    List<QueryHandler<?, ?>> queryHandlers,
    List<IntegrationEventHandler<?>> eventHandlers) {

  /** Copies the lists. */
  public HandlerSet {
    Objects.requireNonNull(module, "module");
    commandHandlers = commandHandlers == null ? List.of() : List.copyOf(commandHandlers);
    queryHandlers = queryHandlers == null ? List.of() : List.copyOf(queryHandlers);
    eventHandlers = eventHandlers == null ? List.of() : List.copyOf(eventHandlers);
  }
}
