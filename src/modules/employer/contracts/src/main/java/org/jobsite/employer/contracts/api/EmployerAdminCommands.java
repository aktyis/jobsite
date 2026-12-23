package org.jobsite.employer.contracts.api;

import org.jobsite.buildingblocks.contracts.StaffOnly;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Account administration (US-52) and revocation (US-32) for BC-14 (package §9.3). */
@StaffOnly
public interface EmployerAdminCommands {

  /** Deactivates the employer; publishes {@code EmployerDeactivated} #21d. */
  Result<Void> deactivate(EmployerId employerId, AdminId adminId, String reason);

  /** Bans the employer; publishes {@code EmployerDeactivated} #21d. */
  Result<Void> ban(EmployerId employerId, AdminId adminId, String reason);

  /** Reinstates the employer; publishes {@code EmployerReactivated} #51. */
  Result<Void> reinstate(EmployerId employerId, AdminId adminId);

  /**
   * Revokes the verification; publishes {@code EmployerVerificationRevoked} #50. {@code
   * actingStaff} is a VERIFICATION_OFFICER or ADMIN user account (G-EV-03, XR-28).
   */
  Result<Void> revokeVerification(EmployerId employerId, UserAccountId actingStaff, String reason);
}
