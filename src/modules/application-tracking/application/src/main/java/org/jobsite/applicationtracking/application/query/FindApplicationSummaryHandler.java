package org.jobsite.applicationtracking.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.contracts.api.ApplicationSummaryView;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.repository.ApplicationRepository;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;

/** Behind {@code ApplicationReader}: no personal data, an unknown id is an empty Optional. */
public final class FindApplicationSummaryHandler
    implements QueryHandler<FindApplicationSummary, Optional<ApplicationSummaryView>> {

  private final ApplicationRepository applications;

  public FindApplicationSummaryHandler(ApplicationRepository applications) {
    this.applications = Objects.requireNonNull(applications, "applications");
  }

  @Override
  public Class<FindApplicationSummary> queryType() {
    return FindApplicationSummary.class;
  }

  @Override
  public Result<Optional<ApplicationSummaryView>> handle(FindApplicationSummary query) {
    Optional<Application> found = applications.findById(new ApplicationId(query.applicationId()));
    return Result.success(found.map(ApplicationViews::summary));
  }
}
