package org.jobsite.backoffice.domain.port;

import org.jobsite.backoffice.domain.model.AccountSummary;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** BC-02 administrative operations. Every outage is a Failure, never an exception. */
public interface JobSeekerAdminPort {

  Result<Void> deactivate(JobSeekerId id, String reason, AdminId admin);

  Result<Void> reactivate(JobSeekerId id, AdminId admin);

  Result<PagedItems<AccountSummary>> searchJobSeekers(String accountStatus, int page, int size);
}
