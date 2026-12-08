package org.jobsite.buildingblocks.testing;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.MessageContextHolder;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.application.internal.HandlerRegistry;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/**
 * {@link CommandBus} and {@link QueryBus} for acceptance tests (Foundations §5.6, §5.9, §10.3): the
 * routing of the production buses over in-memory fakes, without Spring or a database.
 *
 * <ul>
 *   <li>K-40: {@link #of(HandlerSet...)} fails with {@link IllegalStateException} for duplicate
 *       command or query types; an unregistered type throws {@link IllegalStateException}.
 *   <li>K-41: a {@code Failure} is returned unchanged and an exception propagates; in both cases
 *       the events a {@link RecordingEventPublisher} recorded during that send are discarded (fakes
 *       of repositories are not rolled back: assert on results and events).
 *   <li>K-42: a {@link RecordingEventPublisher} used inside an ask throws {@link
 *       IllegalStateException}; a query handler cannot send commands.
 *   <li>K-47: a nested send to another module is a separate unit (its events survive a later
 *       failure of the caller); a send to the caller's own module throws {@link
 *       IllegalStateException}; a nested ask is allowed.
 * </ul>
 *
 * <p>Subscribers: {@link #deliver(String, EventEnvelope)} and {@link #publish(EventEnvelope)} run
 * event handlers the way the production inbox does: inside an EVENT frame of the subscriber's
 * module, so a {@code Failure} or exception discards the events the handler recorded, a send to the
 * subscriber's own module throws and a send to another module is a nested unit (review arch S1).
 *
 * <p>Message context (K-44, Q-BC01-P02): the bus is also the {@link MessageContextHolder}. A plain
 * top-level send gets a new correlation id, no causation and {@link Actor#system()} (there is no
 * {@code CurrentUser} here); {@link #send(Command, MessageContext)} uses the given context; a
 * nested send inherits its caller's; an event delivery uses the envelope's correlation id, the
 * envelope's event id as causation and {@link Actor#system()}. {@link
 * RecordingEventPublisher#published()} shows the context of each recorded event.
 *
 * <p>State is per thread; an instance may be shared by tests running on different threads.
 */
public final class InMemoryBus implements CommandBus, QueryBus, MessageContextHolder {

  private final HandlerRegistry registry;

  private InMemoryBus(HandlerRegistry registry) {
    this.registry = registry;
  }

  /**
   * A bus over the given handler sets.
   *
   * @throws IllegalStateException for duplicate command or query types (K-40)
   */
  public static InMemoryBus of(HandlerSet... handlerSets) {
    return new InMemoryBus(HandlerRegistry.of(handlerSets));
  }

  @Override
  public <R> Result<R> send(Command<R> command) {
    Objects.requireNonNull(command, "command");
    HandlerRegistry.Route<CommandHandler<?, ?>> route = registry.commandRoute(command.getClass());
    UnitOfWork.Frame caller = UnitOfWork.current();
    if (caller == null) {
      return run(command, route, newTopLevelContext());
    }
    if (caller.kind == UnitOfWork.Kind.QUERY) {
      throw new IllegalStateException(
          "a query handler must not send commands (" + command.getClass().getName() + ")");
    }
    if (caller.module.equals(route.module())) {
      throw new IllegalStateException(
          "a handler of module "
              + caller.module
              + " must not send a command of its own module ("
              + command.getClass().getName()
              + ", K-47)");
    }
    return run(command, route, caller.context);
  }

  /**
   * A top-level send under the given {@code SYSTEM} context (Q-BC01-P02), like the production bus.
   *
   * @throws IllegalArgumentException if the actor is not {@code SYSTEM}
   * @throws IllegalStateException inside a send, ask or event delivery
   */
  @Override
  public <R> Result<R> send(Command<R> command, MessageContext context) {
    Objects.requireNonNull(command, "command");
    MessageContext.requireSystem(context);
    HandlerRegistry.Route<CommandHandler<?, ?>> route = registry.commandRoute(command.getClass());
    if (UnitOfWork.current() != null) {
      throw new IllegalStateException(
          "send(command, context) is top-level only; a nested send inherits the caller's context ("
              + command.getClass().getName()
              + ", K-47)");
    }
    return run(command, route, context);
  }

  private static <R> Result<R> run(
      Command<R> command,
      HandlerRegistry.Route<CommandHandler<?, ?>> route,
      MessageContext context) {
    UnitOfWork.Frame frame = UnitOfWork.push(route.module(), UnitOfWork.Kind.COMMAND, context);
    boolean succeeded = false;
    try {
      Result<R> result = HandlerRegistry.invoke(route.handler(), command);
      succeeded = result.isSuccess();
      return result;
    } finally {
      UnitOfWork.pop(frame);
      if (!succeeded) {
        frame.rollback();
      }
    }
  }

  /**
   * The context of the innermost send, ask or event delivery on this thread; outside any, a new
   * top-level context (new correlation id, no causation, {@link Actor#system()}).
   */
  @Override
  public MessageContext current() {
    UnitOfWork.Frame frame = UnitOfWork.current();
    return frame != null ? frame.context : newTopLevelContext();
  }

  /**
   * Whether the calling thread is inside a unit of work started by this kind of bus: a send
   * (including nested sends), an ask, or an event delivery ({@link #deliver(String,
   * EventEnvelope)}, {@link #publish(EventEnvelope)}). It is the in-memory stand-in for "a
   * transaction is active" (production buses run each of these in a transaction, Foundations §5.9).
   *
   * <p>For fakes that must assert no transaction is open when they are called, e.g. a government
   * registry fake checking it is called outside any unit (BC-05, T-SAGA-02, Q-BC05-P10). State is
   * per thread: a worker thread that runs outside any send, ask or delivery sees {@code false},
   * even while another thread is inside one. False again once the unit returns, fails or throws.
   */
  public boolean insideUnit() {
    return UnitOfWork.current() != null;
  }

  private static MessageContext newTopLevelContext() {
    return MessageContext.system(UUID.randomUUID(), null);
  }

  /**
   * Runs the named event handler with the envelope, like one inbox row in production.
   *
   * @throws IllegalStateException for an unknown handler name or a payload of the wrong class
   */
  public Result<Void> deliver(String handlerName, EventEnvelope<?> envelope) {
    Objects.requireNonNull(handlerName, "handlerName");
    Objects.requireNonNull(envelope, "envelope");
    HandlerRegistry.EventRoute route =
        registry
            .eventRoute(handlerName)
            .orElseThrow(
                () -> new IllegalStateException("no event handler named '" + handlerName + "'"));
    return deliver(route, envelope);
  }

  /**
   * Runs every handler subscribed to the envelope's event type, in registration order, each as its
   * own unit (one result per subscription; empty if nobody subscribes).
   */
  public List<Result<Void>> publish(EventEnvelope<?> envelope) {
    Objects.requireNonNull(envelope, "envelope");
    return registry.subscriptions(envelope.eventType()).stream()
        .map(route -> deliver(route, envelope))
        .toList();
  }

  private Result<Void> deliver(HandlerRegistry.EventRoute route, EventEnvelope<?> envelope) {
    UnitOfWork.Frame frame =
        UnitOfWork.push(
            route.module(),
            UnitOfWork.Kind.EVENT,
            MessageContext.system(envelope.correlationId(), envelope.eventId()));
    boolean succeeded = false;
    try {
      Result<Void> result =
          Objects.requireNonNull(
              invoke(route.handler(), envelope), () -> route.handler().name() + " returned null");
      succeeded = result.isSuccess();
      return result;
    } finally {
      UnitOfWork.pop(frame);
      if (!succeeded) {
        frame.rollback();
      }
    }
  }

  @SuppressWarnings("unchecked") // checked with isInstance before the cast
  private static <E extends IntegrationEvent> Result<Void> invoke(
      IntegrationEventHandler<E> handler, EventEnvelope<?> envelope) {
    if (!handler.eventType().isInstance(envelope.payload())) {
      throw new IllegalStateException(
          handler.name()
              + " expects "
              + handler.eventType().getName()
              + " but the payload is "
              + envelope.payload().getClass().getName());
    }
    return handler.handle((EventEnvelope<E>) envelope);
  }

  @Override
  public <R> Result<R> ask(Query<R> query) {
    Objects.requireNonNull(query, "query");
    HandlerRegistry.Route<QueryHandler<?, ?>> route = registry.queryRoute(query.getClass());
    UnitOfWork.Frame frame = UnitOfWork.push(route.module(), UnitOfWork.Kind.QUERY, current());
    try {
      return HandlerRegistry.invoke(route.handler(), query);
    } finally {
      UnitOfWork.pop(frame);
    }
  }
}
