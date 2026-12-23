package org.jobsite.employer.contracts.api;

import org.jobsite.buildingblocks.contracts.StaffOnly;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * Officer decisions for BC-14 (US-31, package §9.3). {@code officerId} is the acting staff user
 * account (G-XQ-12).
 */
@StaffOnly
public interface VerificationOfficerCommands {

  /** Approves the open verification request (publishes #21a with method MANUAL). */
  Result<Void> approve(EmployerId employerId, UserAccountId officerId);

  /** Rejects the open verification request; publishes {@code EmployerVerificationRejected} #49. */
  Result<Void> reject(EmployerId employerId, UserAccountId officerId, String reason);

  /** Records that the officer contacted the employer. */
  Result<Void> markContacted(EmployerId employerId, UserAccountId officerId, String note);

  /** Puts the request back into manual review (BC-14 command, XR-28). */
  Result<Void> returnToManualReview(EmployerId employerId, UserAccountId officerId);
}
