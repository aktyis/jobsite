package org.jobsite.employer.contracts.events;

import java.util.List;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * Event Map #21c EmployerProfileUpdated.
 *
 * <p>Published by {@code CompleteRegistrationStep2}, {@code UpdateCompanyProfile}, {@code SetLogo},
 * {@code AddCompanyImage} and {@code RemoveCompanyImage}.
 *
 * @param employerId the employer
 * @param changedFields names of the changed profile fields
 */
@IntegrationEventType(name = "EmployerProfileUpdated", version = 1, aggregateType = "Employer")
public record EmployerProfileUpdated(EmployerId employerId, List<String> changedFields)
    implements IntegrationEvent {

  /** Partition key: the employer (ordering per employer across both aggregates). */
  @Override
  public String aggregateId() {
    return employerId.value().toString();
  }
}
