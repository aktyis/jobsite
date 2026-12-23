package org.jobsite.applicationtracking.application.query;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.applicationtracking.domain.port.EmployerMembershipPort;
import org.jobsite.applicationtracking.domain.repository.ApplicationReadRepository;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * US-84: the applications of the actor's own employer. The employer comes from the membership,
 * never from the request, so a foreign job id gives an empty page. Purged applications and
 * applications of hidden applicants are excluded by the read repository.
 */
public final class ListEmployerApplicationsHandler
    implements QueryHandler<ListEmployerApplications, Page<EmployerApplicationView>> {

  private final ApplicationReadRepository reads;
  private final EmployerMembershipPort memberships;

  public ListEmployerApplicationsHandler(
      ApplicationReadRepository reads, EmployerMembershipPort memberships) {
    this.reads = Objects.requireNonNull(reads, "reads");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
  }

  @Override
  public Class<ListEmployerApplications> queryType() {
    return ListEmployerApplications.class;
  }

  @Override
  public Result<Page<EmployerApplicationView>> handle(ListEmployerApplications query) {
    Optional<EmployerId> employer =
        query.actor().userAccountId() == null
            ? Optional.empty()
            : memberships.employerOf(query.actor().userAccountId());
    if (employer.isEmpty()) {
      return Result.failure(ApplicationTrackingErrors.notEmployerMember());
    }
    List<Application> rows =
        reads.pageForEmployer(
            employer.get(),
            query.jobPostingId(),
            query.status(),
            Offsets.of(query.page(), query.size()),
            query.size());
    return Result.success(
        new Page<>(
            rows.stream().map(ApplicationViews::employerView).toList(),
            query.page(),
            query.size(),
            reads.countForEmployer(employer.get(), query.jobPostingId(), query.status())));
  }
}
