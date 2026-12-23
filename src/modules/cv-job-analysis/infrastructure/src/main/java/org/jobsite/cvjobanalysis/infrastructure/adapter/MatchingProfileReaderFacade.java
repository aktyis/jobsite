package org.jobsite.cvjobanalysis.infrastructure.adapter;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.application.query.GetJobRequirementProfile;
import org.jobsite.cvjobanalysis.application.query.GetSeekerMatchingProfile;
import org.jobsite.cvjobanalysis.contracts.api.JobRequirementProfileView;
import org.jobsite.cvjobanalysis.contracts.api.MatchingProfileReader;
import org.jobsite.cvjobanalysis.contracts.api.SeekerMatchingProfileView;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;

/**
 * {@link MatchingProfileReader} over the query bus; an unknown profile is empty. Any other failure
 * is an unchecked {@link IllegalStateException}: callers are inbox handlers, so a throw means
 * retry. No owner check is made here; the caller (BC-11, BC-12) must authorise access to a seeker's
 * profile.
 */
public final class MatchingProfileReaderFacade implements MatchingProfileReader {

  private final QueryBus queries;

  public MatchingProfileReaderFacade(QueryBus queries) {
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @Override
  public Optional<SeekerMatchingProfileView> findSeekerMatchingProfile(JobSeekerId jobSeekerId) {
    return optional(queries.ask(new GetSeekerMatchingProfile(jobSeekerId)));
  }

  @Override
  public Optional<JobRequirementProfileView> findJobRequirementProfile(JobPostingId jobPostingId) {
    return optional(queries.ask(new GetJobRequirementProfile(jobPostingId)));
  }

  private static <T> Optional<T> optional(Result<T> r) {
    if (r.isSuccess()) {
      return Optional.of(r.value());
    }
    if (CvJobAnalysisErrors.PROFILE_NOT_FOUND.equals(r.error().code())) {
      return Optional.empty();
    }
    throw new IllegalStateException("profile read failed: " + r.error().code());
  }
}
