package org.jobsite.buildingblocks.application;

import org.jobsite.buildingblocks.domain.Result;

/**
 * Routes a query to its one handler in a read-only transaction (Foundations §5.5, K-40, K-42);
 * inside a handler a nested ask joins the caller's transaction read-only (K-47). A {@link
 * NonTransactionalQueryHandler} asked at top level runs without a transaction.
 */
public interface QueryBus {

  /** Asks the query's handler and returns its result. */
  <R> Result<R> ask(Query<R> query);
}
