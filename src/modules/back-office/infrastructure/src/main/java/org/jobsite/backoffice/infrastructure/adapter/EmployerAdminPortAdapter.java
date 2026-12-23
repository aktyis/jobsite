package org.jobsite.backoffice.infrastructure.adapter;

import java.util.List;
import java.util.Objects;
import org.jobsite.backoffice.domain.model.AccountSummary;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.port.EmployerAdminPort;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerAccountSummary;
import org.jobsite.employer.contracts.api.EmployerAdminCommands;
import org.jobsite.employer.contracts.api.EmployerAdminReader;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.springframework.beans.factory.ObjectProvider;

/** BC-05 account administration and member lookup (package 9.2). */
public final class EmployerAdminPortAdapter implements EmployerAdminPort {

  private final ObjectProvider<EmployerAdminCommands> commands;
  private final ObjectProvider<EmployerAdminReader> reader;
  private final ObjectProvider<EmployerMembershipReader> memberships;

  public EmployerAdminPortAdapter(
      ObjectProvider<EmployerAdminCommands> commands,
      ObjectProvider<EmployerAdminReader> reader,
      ObjectProvider<EmployerMembershipReader> memberships) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.reader = Objects.requireNonNull(reader, "reader");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
  }

  private static final String OWNER = "employer";

  @Override
  public Result<Void> deactivate(EmployerId id, AdminId admin, String reason) {
    return Upstream.call(OWNER, () -> Upstream.get(commands).deactivate(id, admin, reason));
  }

  @Override
  public Result<Void> ban(EmployerId id, AdminId admin, String reason) {
    return Upstream.call(OWNER, () -> Upstream.get(commands).ban(id, admin, reason));
  }

  @Override
  public Result<Void> reinstate(EmployerId id, AdminId admin) {
    return Upstream.call(OWNER, () -> Upstream.get(commands).reinstate(id, admin));
  }

  @Override
  public Result<Void> revokeVerification(EmployerId id, UserAccountId actingStaff, String reason) {
    return Upstream.call(
        OWNER, () -> Upstream.get(commands).revokeVerification(id, actingStaff, reason));
  }

  @Override
  public Result<PagedItems<AccountSummary>> searchEmployers(String status, int page, int size) {
    return Upstream.read(
        OWNER,
        () -> {
          Page<EmployerAccountSummary> found = Upstream.get(reader).search(status, page, size);
          return new PagedItems<>(
              found.items().stream()
                  .map(s ->
                      new AccountSummary(
                          s.employerId().value(),
                          s.companyName(),
                          s.status(),
                          s.verificationStatus(),
                          s.memberCount(),
                          s.registeredAt()))
                  .toList(),
              found.totalItems());
        });
  }

  @Override
  public Result<List<UserAccountId>> memberAccounts(EmployerId id) {
    return Upstream.read(OWNER, () -> Upstream.get(memberships).memberUserAccountIds(id));
  }
}
