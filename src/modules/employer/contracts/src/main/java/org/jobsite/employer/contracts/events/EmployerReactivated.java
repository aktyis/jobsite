package org.jobsite.employer.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * Event Map #51 EmployerReactivated.
 *
 * <p>Published by {@code ReinstateEmployer} (G-EV-04). Postings are not resumed automatically.
 *
 * @param employerId the employer
 * @param reactivatedAt reinstatement time
 */
@IntegrationEventType(name = "EmployerReactivated", version = 1, aggregateType = "Employer")
public record EmployerReactivated(EmployerId employerId, Instant reactivatedAt)
    implements IntegrationEvent {

  /** Partition key: the employer (ordering per employer across both aggregates). */
  @Override
  public String aggregateId() {
    return employerId.value().toString();
  }
}
