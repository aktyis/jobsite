package org.jobsite.employer.domain.port;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.model.MembershipRole;

/** BC-01 identity provisioning (package §9.2); failures carry {@code EMPLOYER_*} codes. */
public interface IdentityProvisioning {

  Result<UserAccountId> createEmployerOwnerAccount(
      String email, String mobileE164, char[] password, Language preferredLanguage);

  /** Compensation of a failed registration (XR-13a). */
  Result<Void> deleteUnactivatedAccount(UserAccountId id);

  Result<Void> grantEmployerRole(UserAccountId target, MembershipRole role);

  Result<Void> revokeEmployerRole(UserAccountId target, MembershipRole role);
}
