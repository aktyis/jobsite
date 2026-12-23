package org.jobsite.kernel.fixture;

import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.DomainEvent;

/** Test-only aggregate root; exposes the protected {@code raise} through {@link #record}. */
public final class SampleAggregate extends AggregateRoot<SampleId> {

  public SampleAggregate(SampleId id) {
    super(id);
  }

  public SampleAggregate(SampleId id, long version) {
    super(id, version);
  }

  public void record(DomainEvent event) {
    raise(event);
  }
}
