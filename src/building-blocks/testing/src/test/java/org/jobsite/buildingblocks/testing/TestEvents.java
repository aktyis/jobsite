package org.jobsite.buildingblocks.testing;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;

/** Event records used by the fixture unit tests. */
final class TestEvents {
  private TestEvents() {}

  @IntegrationEventType(name = "ThingHappened", version = 2, aggregateType = "Thing")
  record ThingHappened(String thingId) implements IntegrationEvent {
    @Override
    public String aggregateId() {
      return thingId;
    }
  }
}
