package org.jobsite.identityaccess.contracts.api;

import java.util.List;
import org.jobsite.buildingblocks.contracts.StaffOnly;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * Staff-only identity administration API of BC-01 (§9.3), used by BC-14. {@code actingAdmin} is
 * the admin's {@link UserAccountId} ({@code AdminId.value = UserAccountId.value}, G-XQ-12).
 */
@StaffOnly
public interface IdentityAdministration {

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
