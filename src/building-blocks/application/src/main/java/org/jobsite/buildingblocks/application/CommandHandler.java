package org.jobsite.buildingblocks.application;

import org.jobsite.buildingblocks.domain.Result;

/**
 * Handles one command type (Foundations §5.5). Constructed only in {@code
 * <Pkg>ApplicationModule.handlers(...)} (§5.6) and invoked by the {@link CommandBus}, which wraps
 * the call in a transaction (K-41).
 *
 * @param <C> command type
 * @param <R> success value type
 */
public interface CommandHandler<C extends Command<R>, R> {

  /** The command class this handler serves (routing key). */
  Class<C> commandType();

  /** Handles the command; expected failures are returned, never thrown. */
  Result<R> handle(C command);
}
