package org.jobsite.cvjobanalysis.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.contracts.api.JobRequirementProfileView;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.repository.JobAnalysisRepository;

/** Read model of the Job Requirement Profile (MatchingProfileReader). */
public final class GetJobRequirementProfileHandler
    implements QueryHandler<GetJobRequirementProfile, JobRequirementProfileView> {

  private final JobAnalysisRepository analyses;

  public GetJobRequirementProfileHandler(JobAnalysisRepository analyses) {
    this.analyses = Objects.requireNonNull(analyses, "analyses");
  }

  @Override
  public Class<GetJobRequirementProfile> queryType() {
    return GetJobRequirementProfile.class;
  }

  @Override
  public Result<JobRequirementProfileView> handle(GetJobRequirementProfile q) {
    return analyses
        .findById(q.jobPostingId())
        .map(a -> Result.success(ProfileViews.job(a)))
        .orElseGet(() -> Result.failure(CvJobAnalysisErrors.profileNotFound()));
  }
}
