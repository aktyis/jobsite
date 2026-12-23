package org.jobsite.archfixture.kernel.domain;

import java.util.ArrayList;
import java.util.List;

public abstract class AggregateRoot<I extends Identifier> extends Entity<I> {
  private final List<DomainEvent> events = new ArrayList<>();

  protected AggregateRoot(I id) {
    super(id);
  }

  protected final void raise(DomainEvent event) {
    events.add(event);
  }

  public final List<DomainEvent> domainEvents() {
    return List.copyOf(events);
  }
}
