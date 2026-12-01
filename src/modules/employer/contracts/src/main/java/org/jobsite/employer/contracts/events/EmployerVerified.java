package org.jobsite.employer.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * Event Map #21a EmployerVerified.
 *
 * <p>Published by {@code MarkVerified} after the verification request reached VERIFIED.
 *
 * @param employerId the employer
 * @param method {@code AUTO} or {@code MANUAL}
 * @param verifiedAt verification time
 */
@IntegrationEventType(name = "EmployerVerified", version = 1, aggregateType = "Employer")
public record EmployerVerified(EmployerId employerId, String method, Instant verifiedAt)
    implements IntegrationEvent {

  /** Partition key: the employer (ordering per employer across both aggregates). */
  @Override
  public String aggregateId() {
    return employerId.value().toString();
  }
}
