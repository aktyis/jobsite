package org.jobsite.jobposting.domain.port;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** The employer a user account belongs to, with the member role (OWNER, RECRUITER). */
public record EmployerMembership(EmployerId employerId, String role) {
  public EmployerMembership {
    Objects.requireNonNull(employerId, "employerId");
    Objects.requireNonNull(role, "role");
  }
}
