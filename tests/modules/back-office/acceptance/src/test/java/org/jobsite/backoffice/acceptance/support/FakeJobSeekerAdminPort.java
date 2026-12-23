package org.jobsite.backoffice.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.backoffice.domain.model.AccountSummary;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.port.JobSeekerAdminPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** BC-04 as seen by BC-14. */
public final class FakeJobSeekerAdminPort extends FakePort implements JobSeekerAdminPort {

  private final List<AccountSummary> accounts = new ArrayList<>();

  FakeJobSeekerAdminPort(CallLog log) {
    super("jobSeekers", log);
  }

  public void account(AccountSummary summary) {
    accounts.add(summary);
  }

  @Override
  public Result<Void> deactivate(JobSeekerId id, String reason, AdminId admin) {
    return call("deactivate", id, id, reason, admin);
  }

  @Override
  public Result<Void> reactivate(JobSeekerId id, AdminId admin) {
    return call("reactivate", id, id, admin);
  }

  @Override
  public Result<PagedItems<AccountSummary>> searchJobSeekers(
      String accountStatus, int page, int size) {
    return call(
        "searchJobSeekers",
        "*",
        () ->
            Slices.page(
                accounts.stream()
                    .filter(a -> accountStatus == null || accountStatus.equals(a.status()))
                    .toList(),
                page,
                size),
        accountStatus,
        page,
        size);
  }
}
