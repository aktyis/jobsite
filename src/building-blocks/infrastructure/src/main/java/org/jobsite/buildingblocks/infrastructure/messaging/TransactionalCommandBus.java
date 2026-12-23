package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.Objects;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.internal.HandlerRegistry;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Production {@link CommandBus} (Foundations §5.5, §5.8).
 *
 * <ul>
 *   <li>K-40: routing through the {@link HandlerRegistry}.
 *   <li>K-41: a top-level send runs in one transaction ({@code PROPAGATION_REQUIRED}); {@code
 *       Failure} marks it rollback-only, an exception rolls it back and propagates.
 *   <li>K-44: correlation id from the request or new; actor from {@link CurrentUser}.
 *   <li>A top-level send inside a transaction the bus did not open (e.g. an {@code @Transactional}
 *       caller) throws {@link IllegalStateException}: joining it would break K-41 (review S6).
 *   <li>K-47: a send issued inside another module's handler runs in a new transaction ({@code
 *       PROPAGATION_REQUIRES_NEW}) with the caller's message context; a send to the handler's own
 *       module, or from a query handler, throws {@link IllegalStateException}.
 *   <li>Q-BC01-P02: {@link #send(Command, MessageContext)} is a top-level send (same transaction
 *       rules) under the given {@code SYSTEM} context; inside a handler it throws {@link
 *       IllegalStateException}.
 * </ul>
 */
public final class TransactionalCommandBus implements CommandBus {

  private final HandlerRegistryProvider handlers;
  private final ExecutionScope scope;
  private final TopLevelContext topLevel;
  private final TransactionTemplate required;
  private final TransactionTemplate requiresNew;

  /** Creates the bus. */
  public TransactionalCommandBus(
      HandlerRegistryProvider handlers,
      PlatformTransactionManager transactions,
      ExecutionScope scope,
      CurrentUser currentUser,
      IdGenerator ids) {
    this.handlers = Objects.requireNonNull(handlers, "handlers");
    this.scope = Objects.requireNonNull(scope, "scope");
    this.topLevel = new TopLevelContext(currentUser, ids);
    this.required = new TransactionTemplate(transactions);
    this.required.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
    this.requiresNew = new TransactionTemplate(transactions);
    this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  @Override
  public <R> Result<R> send(Command<R> command) {
    Objects.requireNonNull(command, "command");
    HandlerRegistry.Route<CommandHandler<?, ?>> route =
        handlers.registry().commandRoute(command.getClass());
    ExecutionScope.Frame caller = scope.current();
    if (caller == null) {
      ForeignTransactions.reject(command);
      return run(command, route, topLevel.create(), required);
    }
    if (caller.kind() == ExecutionScope.Kind.QUERY) {
      throw new IllegalStateException(
          "a query handler must not send commands (" + command.getClass().getName() + ")");
    }
    if (caller.module().equals(route.module())) {
      throw new IllegalStateException(
          "a handler of module "
              + caller.module()
              + " must not send a command of its own module ("
              + command.getClass().getName()
              + ", K-47)");
    }
    return run(command, route, caller.context(), requiresNew);
  }

  @Override
  public <R> Result<R> send(Command<R> command, MessageContext context) {
    Objects.requireNonNull(command, "command");
    MessageContext.requireSystem(context);
    HandlerRegistry.Route<CommandHandler<?, ?>> route =
        handlers.registry().commandRoute(command.getClass());
    if (scope.current() != null) {
      throw new IllegalStateException(
          "send(command, context) is top-level only; a nested send inherits the caller's context ("
              + command.getClass().getName()
              + ", K-47)");
    }
    ForeignTransactions.reject(command);
    return run(command, route, context, required);
  }

  private <R> Result<R> run(
      Command<R> command,
      HandlerRegistry.Route<CommandHandler<?, ?>> route,
      MessageContext context,
      TransactionTemplate transaction) {
    ExecutionScope.Frame frame =
        new ExecutionScope.Frame(route.module(), ExecutionScope.Kind.COMMAND, context);
    return transaction.execute(status ->
        scope.call(
            frame,
            () -> {
              Result<R> result = HandlerRegistry.invoke(route.handler(), command);
              if (result.isFailure()) {
                status.setRollbackOnly();
              }
              return result;
            }));
  }
}
