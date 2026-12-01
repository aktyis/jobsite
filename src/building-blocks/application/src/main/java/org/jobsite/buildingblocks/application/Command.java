package org.jobsite.buildingblocks.application;

/**
 * A command: a {@code record} with an imperative name from the Tactical Design (Foundations §3.2),
 * handled by exactly one {@link CommandHandler} through the {@link CommandBus}.
 *
 * @param <R> type of the success value
 */
public interface Command<R> {}
