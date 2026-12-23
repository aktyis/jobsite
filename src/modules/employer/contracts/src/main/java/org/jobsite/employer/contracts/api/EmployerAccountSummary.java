package org.jobsite.employer.contracts.api;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * An employer account as shown in the back office (package §9.3).
 *
 * @param employerId the employer
 * @param companyName company name
 * @param companyId company ID
 * @param status employer status name
 * @param verificationStatus verification status name
 * @param memberCount number of members
 * @param registeredAt registration time
 */
public record EmployerAccountSummary(
    EmployerId employerId,
    String companyName,
    String companyId,
    String status,
    String verificationStatus,
    int memberCount,
    Instant registeredAt) {}
