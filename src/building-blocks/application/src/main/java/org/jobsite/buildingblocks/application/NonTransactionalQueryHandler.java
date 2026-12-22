package org.jobsite.buildingblocks.application;

/**
 * A {@link QueryHandler} that opts out of the bus transaction (questions.md P3-KERNEL-NONTX-QUERY):
 * asked at top level, the {@link QueryBus} runs it <b>without</b> a database transaction, so a
 * remote call inside it (for example an HTTP call to a CMS) does not hold a pooled connection for
 * its whole duration. Implement this interface instead of {@link QueryHandler}; the routing is the
 * same.
 *
 * <p>What still applies:
 *
 * <ul>
 *   <li>K-42: {@code EventPublisher.publish} inside the handler throws {@link
 *       IllegalStateException}; a command sent from it throws as from any query handler.
 *   <li>K-44: the message context (correlation id, actor) is set up as for any ask; {@link
 *       MessageContextHolder} and the current user work inside the handler.
 *   <li>A top-level ask inside a transaction the bus did not open still throws.
 * </ul>
 *
 * <p>What changes: database access inside the handler is not wrapped in one transaction. Each
 * statement (or each Spring Data repository call) gets its own short connection and commits on its
 * own, so the handler must only read, and a read made of several statements is not a consistent
 * snapshot. A handler that needs both a remote call and a consistent multi-statement read asks a
 * transactional query of its module for the read part.
 *
 * <p><b>Nested ask</b> (asked from inside another handler): if the caller has a transaction, the
 * handler joins it exactly like any nested ask (K-47: caller's context, sees the caller's
 * uncommitted rows, inside a savepoint that is always rolled back). It is not run outside that
 * transaction: suspending the caller's transaction would keep the caller's connection held anyway
 * and make the handler take a <i>second</i> connection for its own reads, which can exhaust the
 * pool (questions.md §L P1-REV-POOL); the connection a remote call holds there is the caller's
 * choice. If the caller has no transaction (it is itself a non-transactional query), the handler
 * runs without one with the caller's context.
 *
 * <p>JDK only, like the rest of this package: the bus recognises the handler by this type.
 *
 * @param <Q> query type
 * @param <R> success value type
 */
public interface NonTransactionalQueryHandler<Q extends Query<R>, R> extends QueryHandler<Q, R> {}
