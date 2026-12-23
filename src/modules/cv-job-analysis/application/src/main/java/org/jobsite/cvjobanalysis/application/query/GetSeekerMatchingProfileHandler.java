package org.jobsite.cvjobanalysis.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.contracts.api.SeekerMatchingProfileView;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.repository.SeekerAnalysisRepository;

/** Read model of the Seeker Matching Profile (MatchingProfileReader). */
public final class GetSeekerMatchingProfileHandler
    implements QueryHandler<GetSeekerMatchingProfile, SeekerMatchingProfileView> {

  private final SeekerAnalysisRepository analyses;

  public GetSeekerMatchingProfileHandler(SeekerAnalysisRepository analyses) {
    this.analyses = Objects.requireNonNull(analyses, "analyses");
  }

  @Override
  public Class<GetSeekerMatchingProfile> queryType() {
    return GetSeekerMatchingProfile.class;
  }

  @Override
  public Result<SeekerMatchingProfileView> handle(GetSeekerMatchingProfile q) {
    return analyses
        .findById(q.jobSeekerId())
        .map(a -> Result.success(ProfileViews.seeker(a)))
        .orElseGet(() -> Result.failure(CvJobAnalysisErrors.profileNotFound()));
  }
}
