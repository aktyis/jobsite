package org.jobsite.kernel.fixture;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;

/** Test-only integration event WITHOUT {@code @IntegrationEventType} (K-31 negative case). */
public record UnannotatedIntegrationEvent(String sampleId) implements IntegrationEvent {
  @Override
  public String aggregateId() {
    return sampleId;
  }
}
