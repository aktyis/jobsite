package org.jobsite.applicationtracking.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.applicationtracking.domain.repository.ApplicationRepository;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Another seeker's and an unknown application are both {@code _NOT_FOUND}. */
public final class GetMyApplicationHandler
    implements QueryHandler<GetMyApplication, SeekerApplicationDetail> {

  private final ApplicationRepository applications;

  public GetMyApplicationHandler(ApplicationRepository applications) {
    this.applications = Objects.requireNonNull(applications, "applications");
  }

  @Override
  public Class<GetMyApplication> queryType() {
    return GetMyApplication.class;
  }

  @Override
  public Result<SeekerApplicationDetail> handle(GetMyApplication query) {
    JobSeekerId seeker = JobSeekerId.forUserAccount(query.actor().userAccountId());
    Optional<Application> found = applications.findById(query.applicationId());
    if (found.isEmpty() || !seeker.equals(found.get().jobSeekerId())) {
      return Result.failure(ApplicationTrackingErrors.notFound());
    }
    Application a = found.get();
    return Result.success(
        new SeekerApplicationDetail(ApplicationViews.seekerView(a), ApplicationViews.history(a)));
  }
}
