package org.jobsite.employer.contracts.api;

import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * One membership (package §9.3).
 *
 * @param employerId the employer
 * @param userAccountId the member's user account
 * @param role {@code OWNER} or {@code RECRUITER}
 * @param employerStatus the employer's status name
 */
public record EmployerMembershipView(
    EmployerId employerId, UserAccountId userAccountId, String role, String employerStatus) {}
