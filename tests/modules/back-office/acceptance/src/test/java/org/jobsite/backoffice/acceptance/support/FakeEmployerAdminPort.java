package org.jobsite.backoffice.acceptance.support;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jobsite.backoffice.domain.model.AccountSummary;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.port.EmployerAdminPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** BC-05 admin commands and readers as seen by BC-14. */
public final class FakeEmployerAdminPort extends FakePort implements EmployerAdminPort {

  private final List<AccountSummary> accounts = new ArrayList<>();
  private final Map<EmployerId, List<UserAccountId>> members = new HashMap<>();

  FakeEmployerAdminPort(CallLog log) {
    super("employers", log);
  }

  public void account(AccountSummary summary) {
    accounts.add(summary);
  }

  /** The members {@code memberAccounts} returns for the employer, in this order. */
  public void members(EmployerId employer, UserAccountId... users) {
    members.put(employer, List.of(users));
  }

  @Override
  public Result<Void> deactivate(EmployerId id, AdminId admin, String reason) {
    return call("deactivate", id, id, admin, reason);
  }

  @Override
  public Result<Void> ban(EmployerId id, AdminId admin, String reason) {
    return call("ban", id, id, admin, reason);
  }

  @Override
  public Result<Void> reinstate(EmployerId id, AdminId admin) {
    return call("reinstate", id, id, admin);
  }

  @Override
  public Result<Void> revokeVerification(EmployerId id, UserAccountId actingStaff, String reason) {
    return call("revokeVerification", id, id, actingStaff, reason);
  }

  @Override
  public Result<PagedItems<AccountSummary>> searchEmployers(String status, int page, int size) {
    return call(
        "searchEmployers",
        "*",
        () ->
            Slices.page(
                accounts.stream().filter(a -> status == null || status.equals(a.status())).toList(),
                page,
                size),
        status,
        page,
        size);
  }

  @Override
  public Result<List<UserAccountId>> memberAccounts(EmployerId id) {
    return call("memberAccounts", id, () -> members.getOrDefault(id, List.of()), id);
  }
}
