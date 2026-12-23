package org.jobsite.identityaccess.contracts.api;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * Public identity API of BC-01 (§9.3), used by BC-04 and BC-05. The staff-only admin operations
 * live in {@link IdentityAdministration}.
 */
public interface IdentityProvider {

  /** Creates a user account (provisioning by BC-04, BC-05). */
  Result<UserAccountId> createUserAccount(CreateUserAccountRequest request);

  /** Compensation: deletes an account that is not activated yet (XR-13a). */
  Result<Void> deleteUnactivatedAccount(UserAccountId id);

  /** Grants {@code EMPLOYER_OWNER} or {@code EMPLOYER_RECRUITER} only (XR-13b). */
  Result<Void> grantEmployerRole(UserAccountId target, Role role);

  /** Revokes {@code EMPLOYER_OWNER} or {@code EMPLOYER_RECRUITER} only. */
  Result<Void> revokeEmployerRole(UserAccountId target, Role role);
}
