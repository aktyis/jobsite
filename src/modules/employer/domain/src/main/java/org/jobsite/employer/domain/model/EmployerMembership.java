package org.jobsite.employer.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** A user account's membership in an employer (INV-06: one employer per account). */
public record EmployerMembership(UserAccountId userAccountId, MembershipRole role, Instant addedAt)
    implements ValueObject {

  public EmployerMembership {
    Objects.requireNonNull(userAccountId, "userAccountId");
    Objects.requireNonNull(role, "role");
    Objects.requireNonNull(addedAt, "addedAt");
  }
}
