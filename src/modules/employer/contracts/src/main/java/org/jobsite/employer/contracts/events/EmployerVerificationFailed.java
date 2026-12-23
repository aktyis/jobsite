package org.jobsite.employer.contracts.events;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * Event Map #21b EmployerVerificationFailed.
 *
 * <p>Published by {@code RecordAutoCheckResult} when the request moves to MANUAL_REVIEW. {@code
 * aggregateId} is the employer, not the request.
 *
 * @param employerId the employer
 * @param reason why the automatic check failed
 */
@IntegrationEventType(
    name = "EmployerVerificationFailed",
    version = 1,
    aggregateType = "VerificationRequest")
public record EmployerVerificationFailed(EmployerId employerId, String reason)
    implements IntegrationEvent {

  /** Partition key: the employer (ordering per employer across both aggregates). */
  @Override
  public String aggregateId() {
    return employerId.value().toString();
  }
}
