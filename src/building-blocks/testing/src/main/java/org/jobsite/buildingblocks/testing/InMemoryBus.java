package org.jobsite.buildingblocks.testing;

import java.util.Objects;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerRegistry;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;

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
 * <p>State is per thread; an instance may be shared by tests running on different threads.
 */
public final class InMemoryBus implements CommandBus, QueryBus {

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
    if (caller != null) {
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
    }
    UnitOfWork.Frame frame = UnitOfWork.push(route.module(), UnitOfWork.Kind.COMMAND);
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

  @Override
  public <R> Result<R> ask(Query<R> query) {
    Objects.requireNonNull(query, "query");
    HandlerRegistry.Route<QueryHandler<?, ?>> route = registry.queryRoute(query.getClass());
    UnitOfWork.Frame frame = UnitOfWork.push(route.module(), UnitOfWork.Kind.QUERY);
    try {
      return HandlerRegistry.invoke(route.handler(), query);
    } finally {
      UnitOfWork.pop(frame);
    }
  }
}
