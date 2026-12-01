package org.jobsite.employer.contracts.api;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * Membership reads for BC-07, BC-11 and BC-13 ownership checks, BC-15 recipients and BC-14 member
 * logins (package §9.3; shape per Foundations §8.3, XR-19).
 */
public interface EmployerMembershipReader {

  /** The membership of the user account, or empty if it belongs to no employer. */
  Optional<EmployerMembershipView> findByUserAccountId(UserAccountId userAccountId);

  /** Whether the user account is a member (OWNER or RECRUITER) of the employer. */
  boolean isMember(UserAccountId userAccountId, EmployerId employerId);

  /** Whether the user account is an OWNER of the employer. */
  boolean isOwner(UserAccountId userAccountId, EmployerId employerId);

  /**
   * All members of the employer, OWNERs first (then by addedAt), whatever the employer status is.
   * Empty if the employer is unknown (XR-14, G-XQ-09).
   */
  List<UserAccountId> memberUserAccountIds(EmployerId employerId);
}
