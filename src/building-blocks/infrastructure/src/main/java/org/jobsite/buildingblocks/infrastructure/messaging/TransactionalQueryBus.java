package org.jobsite.buildingblocks.infrastructure.messaging;

import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.Objects;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.application.internal.HandlerRegistry;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.springframework.jdbc.datasource.ConnectionHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Production {@link QueryBus} (Foundations §5.5, §5.8).
 *
 * <ul>
 *   <li>K-40: routing through the {@link HandlerRegistry}.
 *   <li>K-42: a top-level ask runs in a read-only transaction that is always rolled back; {@code
 *       EventPublisher.publish} inside it throws {@link IllegalStateException}.
 *   <li>K-47: an ask issued inside a handler joins the caller's transaction with the caller's
 *       message context, inside a JDBC savepoint that is always rolled back, so the callee sees the
 *       caller's uncommitted rows but its own JDBC writes are undone (review S3; deviates from the
 *       literal "SUPPORTS" of §5.8, recorded in the review reply). The caller's transaction is not
 *       marked rollback-only, neither on success nor when the callee throws. JPA entities changed
 *       by a query handler stay in the persistence context, so for JPA the read-only rule is
 *       review-enforced.
 *   <li>A top-level ask inside a transaction the bus did not open throws {@link
 *       IllegalStateException} (review S6).
 *   <li>P3-KERNEL-NONTX-QUERY: a {@link NonTransactionalQueryHandler} asked at top level (or from a
 *       handler that has no transaction) runs without a transaction: no connection is bound for the
 *       call, the frame is still a QUERY frame with the usual context, so {@code
 *       EventPublisher.publish} still throws (K-42). Asked from a handler that has a transaction,
 *       it joins that transaction in a savepoint like any nested ask (K-47); the reasons are on
 *       {@link NonTransactionalQueryHandler}.
 * </ul>
 *
 * <p><b>Why the bus manages the savepoint itself (T-SYS-33).</b> The nested ask used to run as
 * {@code PROPAGATION_NESTED}. That works under a {@code DataSourceTransactionManager} but the host
 * runs Spring Boot's {@code JpaTransactionManager}, whose {@code HibernateJpaDialect} cannot create
 * savepoints ({@code NestedTransactionNotSupportedException}). The bus therefore joins the caller's
 * transaction ({@code PROPAGATION_MANDATORY}) and sets, rolls back and releases a savepoint on the
 * transaction-bound JDBC connection, i.e. the {@link ConnectionHolder} both managers bind to the
 * {@link DataSource} (the JPA manager exposes the Hibernate session's connection there). One code
 * path for both managers; no custom {@code JpaDialect}, which would have to wrap Spring's private
 * Hibernate transaction data and be wired into the entity-manager factory of every JPA module.
 * Before the savepoint the transaction is flushed ({@link TransactionStatus#flush()}: the JPA
 * persistence context, a no-op for JDBC), so the caller's pending entity changes are written before
 * the savepoint and cannot be undone by its rollback (Hibernate would otherwise auto-flush them
 * inside the savepoint and consider them written). A callee exception is rethrown outside the
 * joined transaction template, so Spring does not mark the caller's transaction rollback-only.
 * Trade-off: the bus needs the {@link DataSource} the transaction manager binds; a manager that
 * binds no JDBC connection to it (e.g. JTA) is refused with {@link IllegalStateException} rather
 * than silently losing the savepoint.
 */
public final class TransactionalQueryBus implements QueryBus {

  private final HandlerRegistryProvider handlers;
  private final DataSource dataSource;
  private final ExecutionScope scope;
  private final TopLevelContext topLevel;
  private final TransactionTemplate readOnly;
  private final TransactionTemplate join;

  /** Creates the bus; {@code dataSource} is the one {@code transactions} binds connections to. */
  public TransactionalQueryBus(
      HandlerRegistryProvider handlers,
      PlatformTransactionManager transactions,
      DataSource dataSource,
      ExecutionScope scope,
      CurrentUser currentUser,
      IdGenerator ids) {
    this.handlers = Objects.requireNonNull(handlers, "handlers");
    this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    this.scope = Objects.requireNonNull(scope, "scope");
    this.topLevel = new TopLevelContext(currentUser, ids);
    this.readOnly = new TransactionTemplate(transactions);
    this.readOnly.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
    this.readOnly.setReadOnly(true);
    this.join = new TransactionTemplate(transactions);
    this.join.setPropagationBehavior(TransactionDefinition.PROPAGATION_MANDATORY);
  }

  @Override
  public <R> Result<R> ask(Query<R> query) {
    Objects.requireNonNull(query, "query");
    HandlerRegistry.Route<QueryHandler<?, ?>> route =
        handlers.registry().queryRoute(query.getClass());
    ExecutionScope.Frame caller = scope.current();
    if (caller == null) {
      ForeignTransactions.reject(query);
    }
    MessageContext context = caller == null ? topLevel.create() : caller.context();
    ExecutionScope.Frame frame =
        new ExecutionScope.Frame(route.module(), ExecutionScope.Kind.QUERY, context);
    Supplier<Result<R>> invoke =
        () -> scope.call(frame, () -> HandlerRegistry.invoke(route.handler(), query));
    if (caller != null && TransactionSynchronizationManager.isActualTransactionActive()) {
      return inSavepoint(invoke);
    }
    if (route.handler() instanceof NonTransactionalQueryHandler<?, ?>) {
      return invoke.get(); // opt-in: no transaction, no bound connection (P3-KERNEL-NONTX-QUERY)
    }
    // top level (or a handler without a transaction): a new read-only transaction, rolled back
    return readOnly.execute(status -> {
      try {
        return invoke.get();
      } finally {
        if (status.isNewTransaction()) {
          status.setRollbackOnly(); // a query never commits anything (K-42)
        }
      }
    });
  }

  private <R> Result<R> inSavepoint(Supplier<Result<R>> invoke) {
    Outcome<R> outcome =
        join.execute(status -> {
          status.flush(); // JPA: write the caller's pending changes before the savepoint
          ConnectionHolder holder = boundConnection();
          Savepoint savepoint = savepoint(holder);
          Outcome<R> result;
          try {
            result = new Outcome<>(invoke.get(), null);
          } catch (RuntimeException | Error e) {
            result = new Outcome<>(null, e);
          }
          rollbackTo(holder, savepoint, result.failure());
          return result;
        });
    Objects.requireNonNull(outcome, "outcome");
    if (outcome.failure() instanceof RuntimeException e) {
      throw e;
    }
    if (outcome.failure() instanceof Error e) {
      throw e;
    }
    return outcome.value();
  }

  private ConnectionHolder boundConnection() {
    if (TransactionSynchronizationManager.getResource(dataSource) instanceof ConnectionHolder h) {
      return h;
    }
    throw new IllegalStateException(
        "nested ask: the transaction manager bound no JDBC connection to the DataSource (K-47)");
  }

  private static Savepoint savepoint(ConnectionHolder holder) {
    try {
      return holder.createSavepoint();
    } catch (SQLException e) {
      throw new TransactionSystemException("nested ask: could not create a savepoint", e);
    }
  }

  private static void rollbackTo(ConnectionHolder holder, Savepoint savepoint, Throwable failure) {
    try {
      holder.getConnection().rollback(savepoint);
      holder.getConnection().releaseSavepoint(savepoint);
    } catch (SQLException e) {
      TransactionSystemException ex =
          new TransactionSystemException("nested ask: could not roll back to the savepoint", e);
      if (failure != null) {
        ex.addSuppressed(failure);
      }
      throw ex;
    }
  }

  /** The callee's result or what it threw; rethrown outside the joined transaction template. */
  private record Outcome<R>(Result<R> value, Throwable failure) {}
}
