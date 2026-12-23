package org.jobsite.kernel.fixture;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;

/** Test-only integration event with an explicit version. */
@IntegrationEventType(name = "SampleChanged", version = 3, aggregateType = "Sample")
public record VersionedIntegrationEvent(String sampleId) implements IntegrationEvent {
  @Override
  public String aggregateId() {
    return sampleId;
  }
}
