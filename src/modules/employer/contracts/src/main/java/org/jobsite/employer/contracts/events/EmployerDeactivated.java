package org.jobsite.employer.contracts.events;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * Event Map #21d EmployerDeactivated.
 *
 * <p>Published by {@code DeactivateEmployer} and {@code BanEmployer}.
 *
 * @param employerId the employer
 * @param reason the reason given by the administrator
 */
@IntegrationEventType(name = "EmployerDeactivated", version = 1, aggregateType = "Employer")
public record EmployerDeactivated(EmployerId employerId, String reason)
    implements IntegrationEvent {

  /** Partition key: the employer (ordering per employer across both aggregates). */
  @Override
  public String aggregateId() {
    return employerId.value().toString();
  }
}
