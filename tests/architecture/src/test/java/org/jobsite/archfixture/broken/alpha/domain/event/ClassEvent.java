package org.jobsite.archfixture.broken.alpha.domain.event;

import java.time.Instant;
import org.jobsite.archfixture.kernel.domain.DomainEvent;

/** R14: a domain event must be a record. */
public final class ClassEvent implements DomainEvent {
  @Override
  public Instant occurredAt() {
    return Instant.EPOCH;
  }
}
