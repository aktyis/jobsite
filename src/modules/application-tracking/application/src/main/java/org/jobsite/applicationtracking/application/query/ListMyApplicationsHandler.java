package org.jobsite.applicationtracking.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.repository.ApplicationReadRepository;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** US-83: the seeker sees every application of their own, hidden or not. */
public final class ListMyApplicationsHandler
    implements QueryHandler<ListMyApplications, Page<SeekerApplicationView>> {

  private final ApplicationReadRepository reads;

  public ListMyApplicationsHandler(ApplicationReadRepository reads) {
    this.reads = Objects.requireNonNull(reads, "reads");
  }

  @Override
  public Class<ListMyApplications> queryType() {
    return ListMyApplications.class;
  }

  @Override
  public Result<Page<SeekerApplicationView>> handle(ListMyApplications query) {
    JobSeekerId seeker = JobSeekerId.forUserAccount(query.actor().userAccountId());
    List<Application> rows =
        reads.pageOfSeeker(seeker, Offsets.of(query.page(), query.size()), query.size());
    return Result.success(
        new Page<>(
            rows.stream().map(ApplicationViews::seekerView).toList(),
            query.page(),
            query.size(),
            reads.countOfSeeker(seeker)));
  }
}
