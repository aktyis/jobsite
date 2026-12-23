package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.Objects;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.MessageContextHolder;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;

/**
 * {@link MessageContextHolder} over the {@link ExecutionScope} (K-44, K-47): the context of the
 * innermost command, query or event being handled. Outside any message (e.g. in a controller) it
 * returns a fresh top-level context (request correlation id, current actor).
 */
public final class ScopedMessageContextHolder implements MessageContextHolder {

  private final ExecutionScope scope;
  private final TopLevelContext topLevel;

  /** Creates the holder. */
  public ScopedMessageContextHolder(
      ExecutionScope scope, CurrentUser currentUser, IdGenerator ids) {
    this.scope = Objects.requireNonNull(scope, "scope");
    this.topLevel = new TopLevelContext(currentUser, ids);
  }

  @Override
  public MessageContext current() {
    ExecutionScope.Frame frame = scope.current();
    return frame != null ? frame.context() : topLevel.create();
  }
}
