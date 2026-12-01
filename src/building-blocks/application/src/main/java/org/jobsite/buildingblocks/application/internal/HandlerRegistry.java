package org.jobsite.buildingblocks.application.internal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.IntegrationEvents;
import org.jobsite.buildingblocks.domain.Result;

/**
 * <b>Kernel-internal.</b> Module code never references this type (review arch S2): calling a
 * handler through it bypasses the transaction, the K-47 rules and the message context. Use {@code
 * CommandBus} / {@code QueryBus}.
 *
 * <p>Routing tables built from all {@link HandlerSet}s (Foundations §5.5, §5.6), shared by the
 * production buses and {@code InMemoryBus} so that both route identically.
 *
 * <p>K-40: building the registry fails with {@link IllegalStateException} when two handlers serve
 * the same command type or the same query type, or when two event handlers share a name; looking up
 * an unregistered command or query type throws {@link IllegalStateException}.
 */
public final class HandlerRegistry {

  /**
   * A handler and the module that owns it.
   *
   * @param module owning module
   * @param handler the handler
   * @param <H> handler type
   */
  public record Route<H>(ModuleId module, H handler) {

    /** Requires both parts. */
    public Route {
      Objects.requireNonNull(module, "module");
      Objects.requireNonNull(handler, "handler");
    }
  }

  /**
   * An integration-event subscription.
   *
   * @param module subscriber module
   * @param eventType Event Map name of the subscribed event
   * @param handler the handler
   */
  public record EventRoute(ModuleId module, String eventType, IntegrationEventHandler<?> handler) {

    /** Requires all parts. */
    public EventRoute {
      Objects.requireNonNull(module, "module");
      Objects.requireNonNull(eventType, "eventType");
      Objects.requireNonNull(handler, "handler");
    }
  }

  private final Map<Class<?>, Route<CommandHandler<?, ?>>> commands = new HashMap<>();
  private final Map<Class<?>, Route<QueryHandler<?, ?>>> queries = new HashMap<>();
  private final Map<String, EventRoute> eventHandlersByName = new LinkedHashMap<>();
  private final Map<String, List<EventRoute>> subscriptionsByEventType = new LinkedHashMap<>();

  private HandlerRegistry(Collection<HandlerSet> handlerSets) {
    for (HandlerSet set : handlerSets) {
      Objects.requireNonNull(set, "handler set");
      for (CommandHandler<?, ?> handler : set.commandHandlers()) {
        Class<?> type =
            requireType(Objects.requireNonNull(handler, "command handler").commandType(), handler);
        Route<CommandHandler<?, ?>> previous =
            commands.putIfAbsent(type, new Route<>(set.module(), handler));
        if (previous != null) {
          throw duplicate("command", type, previous.module(), set.module());
        }
      }
      for (QueryHandler<?, ?> handler : set.queryHandlers()) {
        Class<?> type =
            requireType(Objects.requireNonNull(handler, "query handler").queryType(), handler);
        Route<QueryHandler<?, ?>> previous =
            queries.putIfAbsent(type, new Route<>(set.module(), handler));
        if (previous != null) {
          throw duplicate("query", type, previous.module(), set.module());
        }
      }
      for (IntegrationEventHandler<?> handler : set.eventHandlers()) {
        register(set.module(), Objects.requireNonNull(handler, "event handler"));
      }
    }
  }

  /**
   * Builds the routing tables.
   *
   * @throws IllegalStateException for duplicate command/query types or event-handler names, or an
   *     event-handler name that is not {@code "<folder>.<HandlerClass>"} of its module
   */
  public static HandlerRegistry of(Collection<HandlerSet> handlerSets) {
    return new HandlerRegistry(List.copyOf(handlerSets));
  }

  /** {@link #of(Collection)} for an array. */
  public static HandlerRegistry of(HandlerSet... handlerSets) {
    return of(List.of(handlerSets));
  }

  /**
   * The handler of a command class.
   *
   * @throws IllegalStateException if no handler is registered (K-40)
   */
  public Route<CommandHandler<?, ?>> commandRoute(Class<?> commandType) {
    Route<CommandHandler<?, ?>> route = commands.get(commandType);
    if (route == null) {
      throw new IllegalStateException("no command handler registered for " + commandType.getName());
    }
    return route;
  }

  /**
   * The handler of a query class.
   *
   * @throws IllegalStateException if no handler is registered (K-40)
   */
  public Route<QueryHandler<?, ?>> queryRoute(Class<?> queryType) {
    Route<QueryHandler<?, ?>> route = queries.get(queryType);
    if (route == null) {
      throw new IllegalStateException("no query handler registered for " + queryType.getName());
    }
    return route;
  }

  /** The subscriptions of an event type, in registration order (empty if none). */
  public List<EventRoute> subscriptions(String eventType) {
    return subscriptionsByEventType.getOrDefault(eventType, List.of());
  }

  /** Every subscription, in registration order. */
  public List<EventRoute> allSubscriptions() {
    return List.copyOf(eventHandlersByName.values());
  }

  /** The subscription of the event handler with this name, if any. */
  public Optional<EventRoute> eventRoute(String handlerName) {
    return Optional.ofNullable(eventHandlersByName.get(handlerName));
  }

  /** The event handler with this name, if it belongs to the module. */
  public Optional<IntegrationEventHandler<?>> eventHandler(ModuleId module, String handlerName) {
    EventRoute route = eventHandlersByName.get(handlerName);
    return route != null && route.module().equals(module)
        ? Optional.of(route.handler())
        : Optional.empty();
  }

  /**
   * Invokes a routed command handler with its command (the routing table guarantees the handler
   * serves the command's class).
   */
  @SuppressWarnings("unchecked")
  public static <R> Result<R> invoke(CommandHandler<?, ?> handler, Command<R> command) {
    return Objects.requireNonNull(
        ((CommandHandler<Command<R>, R>) handler).handle(command),
        () -> handler.getClass().getName() + " returned null");
  }

  /** Invokes a routed query handler with its query. */
  @SuppressWarnings("unchecked")
  public static <R> Result<R> invoke(QueryHandler<?, ?> handler, Query<R> query) {
    return Objects.requireNonNull(
        ((QueryHandler<Query<R>, R>) handler).handle(query),
        () -> handler.getClass().getName() + " returned null");
  }

  private void register(ModuleId module, IntegrationEventHandler<?> handler) {
    String name = handler.name();
    if (name == null
        || !name.startsWith(module.folder() + ".")
        || name.length() <= module.folder().length() + 1) {
      throw new IllegalStateException(
          "event handler name must be '"
              + module.folder()
              + ".<HandlerClass>', was '"
              + name
              + "'");
    }
    Class<?> eventClass = handler.eventType();
    if (eventClass == null) {
      throw new IllegalStateException("event handler " + name + " returns no eventType()");
    }
    String eventType = IntegrationEvents.typeOf(handler.eventType()).name();
    List<EventRoute> existing = subscriptionsByEventType.getOrDefault(eventType, List.of());
    if (!existing.isEmpty() && existing.get(0).handler().eventType() != eventClass) {
      throw new IllegalStateException(
          "event type '"
              + eventType
              + "' is claimed by two classes: "
              + existing.get(0).handler().eventType().getName()
              + " and "
              + eventClass.getName());
    }
    EventRoute route = new EventRoute(module, eventType, handler);
    if (eventHandlersByName.putIfAbsent(name, route) != null) {
      throw new IllegalStateException("two event handlers are named '" + name + "'");
    }
    subscriptionsByEventType.computeIfAbsent(eventType, k -> new ArrayList<>()).add(route);
  }

  private static Class<?> requireType(Class<?> type, Object handler) {
    if (type == null) {
      throw new IllegalStateException(handler.getClass().getName() + " declares no message type");
    }
    return type;
  }

  private static IllegalStateException duplicate(
      String kind, Class<?> type, ModuleId first, ModuleId second) {
    return new IllegalStateException(
        "two handlers registered for "
            + kind
            + " "
            + type.getName()
            + " (modules "
            + first
            + " and "
            + second
            + ")");
  }
}
