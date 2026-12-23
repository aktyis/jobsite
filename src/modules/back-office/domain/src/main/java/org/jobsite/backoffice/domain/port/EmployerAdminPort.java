package org.jobsite.backoffice.domain.port;

import java.util.List;
import org.jobsite.backoffice.domain.model.AccountSummary;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** BC-05 administrative operations and its member lookup. */
public interface EmployerAdminPort {

  Result<Void> deactivate(EmployerId id, AdminId admin, String reason);

  Result<Void> ban(EmployerId id, AdminId admin, String reason);

  Result<Void> reinstate(EmployerId id, AdminId admin);

  Result<Void> revokeVerification(EmployerId id, UserAccountId actingStaff, String reason);

  Result<PagedItems<AccountSummary>> searchEmployers(String status, int page, int size);

  Result<List<UserAccountId>> memberAccounts(EmployerId id);
}
