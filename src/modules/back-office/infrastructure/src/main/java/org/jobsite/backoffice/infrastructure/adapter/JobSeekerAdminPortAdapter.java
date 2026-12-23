package org.jobsite.backoffice.infrastructure.adapter;

import java.util.Objects;
import org.jobsite.backoffice.domain.model.AccountSummary;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.port.JobSeekerAdminPort;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAccountSummary;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAdminCommands;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAdminReader;
import org.springframework.beans.factory.ObjectProvider;

/** BC-04 account administration (package 9.2). */
public final class JobSeekerAdminPortAdapter implements JobSeekerAdminPort {

  private final ObjectProvider<JobSeekerAdminCommands> commands;
  private final ObjectProvider<JobSeekerAdminReader> reader;

  public JobSeekerAdminPortAdapter(
      ObjectProvider<JobSeekerAdminCommands> commands,
      ObjectProvider<JobSeekerAdminReader> reader) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  private static final String OWNER = "job-seeker-profile";

  @Override
  public Result<Void> deactivate(JobSeekerId id, String reason, AdminId admin) {
    return Upstream.call(OWNER, () -> Upstream.get(commands).deactivate(id, reason, admin));
  }

  @Override
  public Result<Void> reactivate(JobSeekerId id, AdminId admin) {
    return Upstream.call(OWNER, () -> Upstream.get(commands).reactivate(id, admin));
  }

  @Override
  public Result<PagedItems<AccountSummary>> searchJobSeekers(
      String accountStatus, int page, int size) {
    return Upstream.read(
        OWNER,
        () -> {
          Page<JobSeekerAccountSummary> found =
              Upstream.get(reader).search(accountStatus, page, size);
          return new PagedItems<>(
              found.items().stream()
                  .map(s ->
                      new AccountSummary(
                          s.jobSeekerId().value(),
                          displayName(s.firstName(), s.lastName()),
                          s.accountStatus(),
                          null,
                          0,
                          s.registeredAt()))
                  .toList(),
              found.totalItems());
        });
  }

  private static String displayName(String first, String last) {
    return ((first == null ? "" : first) + " " + (last == null ? "" : last)).strip();
  }
}
