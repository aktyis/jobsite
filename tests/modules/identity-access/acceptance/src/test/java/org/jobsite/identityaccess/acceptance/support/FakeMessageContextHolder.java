package org.jobsite.identityaccess.acceptance.support;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.MessageContextHolder;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/**
 * {@code FakeMessageContextHolder} of package §13.2: the context of the {@code InMemoryBus} call in
 * progress, unless a test sets a caller actor. That stands in for a nested call from another module
 * (e.g. BC-05 {@code AddMember} run by an employer OWNER calling {@code grantEmployerRole}), which
 * the in-memory bus cannot start with a USER actor at top level.
 */
public final class FakeMessageContextHolder implements MessageContextHolder {

  private MessageContextHolder delegate;
  private Actor callerActor;

  /** Binds the bus once it exists. */
  public void delegateTo(MessageContextHolder delegate) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
  }

  /** Calls made from now on run as if {@code actor} had started them; {@code null} resets. */
  public void actAs(Actor actor) {
    this.callerActor = actor;
  }

  @Override
  public MessageContext current() {
    MessageContext context =
        delegate != null ? delegate.current() : MessageContext.system(UUID.randomUUID(), null);
    if (callerActor == null) {
      return context;
    }
    return new MessageContext(context.correlationId(), context.causationId(), callerActor);
  }
}
