package org.jobsite.employer.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * Event Map #50 EmployerVerificationRevoked.
 *
 * <p>Published by {@code RevokeVerification} (G-EV-03).
 *
 * @param employerId the employer
 * @param reason the reason for the revocation
 * @param revokedAt revocation time
 */
@IntegrationEventType(name = "EmployerVerificationRevoked", version = 1, aggregateType = "Employer")
public record EmployerVerificationRevoked(EmployerId employerId, String reason, Instant revokedAt)
    implements IntegrationEvent {

  /** Partition key: the employer (ordering per employer across both aggregates). */
  @Override
  public String aggregateId() {
    return employerId.value().toString();
  }
}
