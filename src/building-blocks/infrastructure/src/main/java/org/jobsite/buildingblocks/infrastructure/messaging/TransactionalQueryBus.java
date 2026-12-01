package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.Objects;
import org.jobsite.buildingblocks.application.HandlerRegistry;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Production {@link QueryBus} (Foundations §5.5, §5.8).
 *
 * <ul>
 *   <li>K-40: routing through the {@link HandlerRegistry}.
 *   <li>K-42: a top-level ask runs in a read-only transaction that is always rolled back; {@code
 *       EventPublisher.publish} inside it throws {@link IllegalStateException}.
 *   <li>K-47: an ask issued inside a handler joins the caller's transaction ({@code
 *       PROPAGATION_SUPPORTS}, read-only for the callee) with the caller's message context.
 * </ul>
 */
public final class TransactionalQueryBus implements QueryBus {

  private final HandlerRegistryProvider handlers;
  private final ExecutionScope scope;
  private final TopLevelContext topLevel;
  private final TransactionTemplate readOnly;
  private final TransactionTemplate joinReadOnly;

  /** Creates the bus. */
  public TransactionalQueryBus(
      HandlerRegistryProvider handlers,
      PlatformTransactionManager transactions,
      ExecutionScope scope,
      CurrentUser currentUser,
      IdGenerator ids) {
    this.handlers = Objects.requireNonNull(handlers, "handlers");
    this.scope = Objects.requireNonNull(scope, "scope");
    this.topLevel = new TopLevelContext(currentUser, ids);
    this.readOnly = new TransactionTemplate(transactions);
    this.readOnly.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
    this.readOnly.setReadOnly(true);
    this.joinReadOnly = new TransactionTemplate(transactions);
    this.joinReadOnly.setPropagationBehavior(TransactionDefinition.PROPAGATION_SUPPORTS);
    this.joinReadOnly.setReadOnly(true);
  }

  @Override
  public <R> Result<R> ask(Query<R> query) {
    Objects.requireNonNull(query, "query");
    HandlerRegistry.Route<QueryHandler<?, ?>> route =
        handlers.registry().queryRoute(query.getClass());
    ExecutionScope.Frame caller = scope.current();
    MessageContext context = caller == null ? topLevel.create() : caller.context();
    TransactionTemplate transaction = caller == null ? readOnly : joinReadOnly;
    ExecutionScope.Frame frame =
        new ExecutionScope.Frame(route.module(), ExecutionScope.Kind.QUERY, context);
    return transaction.execute(status ->
        scope.call(
            frame,
            () -> {
              try {
                return HandlerRegistry.invoke(route.handler(), query);
              } finally {
                if (status.isNewTransaction()) {
                  status.setRollbackOnly(); // a query never commits anything (K-42)
                }
              }
            }));
  }
}
