package org.jobsite.backoffice.domain.port;

import java.util.List;
import org.jobsite.backoffice.domain.model.AccessHistoryItem;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** BC-01 account administration. */
public interface IdentityAdminPort {

  Result<Void> triggerPasswordReset(UserAccountId target, AdminId admin);

  Result<Void> unlockAccount(UserAccountId target, AdminId admin);

  Result<Void> disableUserAccount(UserAccountId target, AdminId admin, String reasonCode);

  Result<Void> enableUserAccount(UserAccountId target, AdminId admin);

  Result<List<AccessHistoryItem>> recentAccessHistory(UserAccountId target, int limit);
}
