package org.jobsite.buildingblocks.application;

import org.jobsite.buildingblocks.domain.Result;

/**
 * Routes a command to its one handler (Foundations §5.5).
 *
 * <ul>
 *   <li>K-40: an unregistered command type throws {@link IllegalStateException}.
 *   <li>K-41: one transaction per top-level send; {@code Success} commits, {@code Failure} rolls
 *       back and is returned, an exception rolls back and propagates.
 *   <li>K-47: a send to another module from inside a handler runs in its own transaction; a send to
 *       the handler's own module throws {@link IllegalStateException}.
 * </ul>
 */
public interface CommandBus {

  /** Sends the command to its handler and returns the handler's result. */
  <R> Result<R> send(Command<R> command);

  /**
   * Sends the command as a <b>top-level</b> send under the given context (Q-BC01-P02): every
   * envelope published while handling it, and by nested cross-module sends (K-47), carries the
   * context's {@code correlationId} and {@code causationId}. Same transaction rules as {@link
   * #send(Command)} (K-41). Meant for scheduled jobs that continue a journey, e.g. an ack whose
   * causation is the event that started it; build the context with {@link
   * MessageContext#system(java.util.UUID, java.util.UUID)}.
   *
   * @throws IllegalArgumentException if the context's actor is not {@code SYSTEM}
   * @throws IllegalStateException if called while a command, query or event is being handled
   *     (nested sends always inherit the caller's context, K-47)
   */
  <R> Result<R> send(Command<R> command, MessageContext context);
}
