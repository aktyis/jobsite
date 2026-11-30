package org.jobsite.archfixture.kernel.domain;

import java.time.Instant;

public interface DomainEvent {
  Instant occurredAt();
}
