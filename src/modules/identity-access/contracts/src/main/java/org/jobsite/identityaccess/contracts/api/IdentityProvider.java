package org.jobsite.identityaccess.contracts.api;

import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * Public identity API of BC-01 (§9.3), used by BC-04, BC-05 and BC-14. {@code actingAdmin} is the
 * admin's {@link UserAccountId} ({@code AdminId.value = UserAccountId.value}, G-XQ-12).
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

  /** Admin: sends a password reset code to the target. */
  Result<Void> triggerPasswordReset(UserAccountId target, UserAccountId actingAdmin);

  /** Admin: unlocks a locked account. */
  Result<Void> unlockAccount(UserAccountId target, UserAccountId actingAdmin);

  /** Admin: disables login; idempotent on a DISABLED account (G-XQ-11). */
  Result<Void> disableUserAccount(
      UserAccountId target, UserAccountId actingAdmin, String reasonCode);

  /** Admin: re-enables login; idempotent on an ACTIVE account (G-XQ-11). */
  Result<Void> enableUserAccount(UserAccountId target, UserAccountId actingAdmin);

  /** Admin: assigns a role. */
  Result<Void> assignRole(UserAccountId target, Role role, UserAccountId actingAdmin);

  /** Admin: revokes a role. */
  Result<Void> revokeRole(UserAccountId target, Role role, UserAccountId actingAdmin);

  /** Most recent access-log entries of the target, newest first (US-53 AC2). */
  List<AccessLogEntryView> recentAccessHistory(UserAccountId target, int limit);
}
