package org.jobsite.buildingblocks.application;

/**
 * A query: a {@code record} with a noun-phrase name (Foundations §3.2), handled by exactly one
 * {@link QueryHandler} through the {@link QueryBus}; read-only.
 *
 * @param <R> type of the success value
 */
public interface Query<R> {}
