package org.jobsite.matching.domain.port;

import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** The employer a user belongs to and the role there. */
public record EmployerMembership(EmployerId employerId, MembershipRole role) {}
