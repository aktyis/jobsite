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
}
