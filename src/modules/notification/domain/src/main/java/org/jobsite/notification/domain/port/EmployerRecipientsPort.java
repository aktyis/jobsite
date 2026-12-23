package org.jobsite.notification.domain.port;

import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** All member accounts of an employer, OWNER first. */
public interface EmployerRecipientsPort {

  Result<List<UserAccountId>> memberAccounts(EmployerId employerId);
}
