package org.jobsite.employer.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * Event Map #20 EmployerActivated.
 *
 * <p>Published by {@code ActivateEmployerAccount}; starts the automatic verification.
 *
 * @param employerId the employer
 * @param activatedAt activation time
 */
@IntegrationEventType(name = "EmployerActivated", version = 1, aggregateType = "Employer")
public record EmployerActivated(EmployerId employerId, Instant activatedAt)
    implements IntegrationEvent {

  /** Partition key: the employer (ordering per employer across both aggregates). */
  @Override
  public String aggregateId() {
    return employerId.value().toString();
  }
}
