package org.jobsite.employer.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * Event Map #49 EmployerVerificationRejected.
 *
 * <p>Published by {@code RejectVerification} (officer, G-EV-02). {@code aggregateId} is the
 * employer, not the request.
 *
 * @param employerId the employer
 * @param reason the officer's reason
 * @param rejectedAt rejection time
 */
@IntegrationEventType(
    name = "EmployerVerificationRejected",
    version = 1,
    aggregateType = "VerificationRequest")
public record EmployerVerificationRejected(EmployerId employerId, String reason, Instant rejectedAt)
    implements IntegrationEvent {

  /** Partition key: the employer (ordering per employer across both aggregates). */
  @Override
  public String aggregateId() {
    return employerId.value().toString();
  }
}
