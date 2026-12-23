package org.jobsite.kernel.fixture;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;

/** Test-only integration event with the annotation and the default version. */
@IntegrationEventType(name = "SampleHappened", aggregateType = "Sample")
public record SampleIntegrationEvent(String sampleId) implements IntegrationEvent {
  @Override
  public String aggregateId() {
    return sampleId;
  }
}
