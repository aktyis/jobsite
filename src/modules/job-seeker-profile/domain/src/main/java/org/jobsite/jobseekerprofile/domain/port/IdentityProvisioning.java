package org.jobsite.jobseekerprofile.domain.port;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** BC-01 account provisioning (package §7.1, synchronous). */
public interface IdentityProvisioning {

  /** Creates an unactivated SEEKER account; the caller wipes the password afterwards. */
  Result<UserAccountId> createSeekerAccount(
      String email, String mobileE164, char[] password, Language preferredLanguage);

  /** Compensation when the seeker insert fails after provisioning. */
  Result<Void> deleteUnactivatedAccount(UserAccountId id);
}
