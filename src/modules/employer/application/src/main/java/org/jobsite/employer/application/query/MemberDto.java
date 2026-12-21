package org.jobsite.employer.application.query;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** One member of an employer. */
public record MemberDto(UserAccountId userAccountId, String role, Instant addedAt) {}
