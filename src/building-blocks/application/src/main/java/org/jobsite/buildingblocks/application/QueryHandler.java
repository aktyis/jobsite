package org.jobsite.buildingblocks.application;

import org.jobsite.buildingblocks.domain.Result;

/**
 * Handles one query type (Foundations §5.5), in a read-only transaction (K-42). A handler that must
 * not hold a transaction (e.g. it makes a remote call) implements {@link
 * NonTransactionalQueryHandler} instead.
 *
 * @param <Q> query type
 * @param <R> success value type
 */
public interface QueryHandler<Q extends Query<R>, R> {

  /** The query class this handler serves (routing key). */
  Class<Q> queryType();

  /** Handles the query; expected failures are returned, never thrown. */
  Result<R> handle(Q query);
}
