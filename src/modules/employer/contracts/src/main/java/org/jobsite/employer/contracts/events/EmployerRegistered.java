package org.jobsite.employer.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * Event Map #19 EmployerRegistered.
 *
 * <p>Published by {@code RegisterEmployer}. No owner user-account ID (XR-14, G-XQ-08).
 *
 * @param employerId the new employer
 * @param registeredAt registration time
 */
@IntegrationEventType(name = "EmployerRegistered", version = 1, aggregateType = "Employer")
public record EmployerRegistered(EmployerId employerId, Instant registeredAt)
    implements IntegrationEvent {

  /** Partition key: the employer (ordering per employer across both aggregates). */
  @Override
  public String aggregateId() {
    return employerId.value().toString();
  }
}
