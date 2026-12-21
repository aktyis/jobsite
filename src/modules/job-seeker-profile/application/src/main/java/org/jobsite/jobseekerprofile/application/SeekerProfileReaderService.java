package org.jobsite.jobseekerprofile.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.application.query.FindConfirmedProfileQuery;
import org.jobsite.jobseekerprofile.application.query.FindParseDecisionsQuery;
import org.jobsite.jobseekerprofile.contracts.api.ConfirmedSeekerProfile;
import org.jobsite.jobseekerprofile.contracts.api.ParseDecisionDto;
import org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader;

/** {@link SeekerProfileReader} over the query bus (K-47 provider rule). */
final class SeekerProfileReaderService implements SeekerProfileReader {

  private final QueryBus queries;

  SeekerProfileReaderService(QueryBus queries) {
    this.queries = queries;
  }

  @Override
  public Optional<ConfirmedSeekerProfile> findConfirmedProfile(JobSeekerId jobSeekerId) {
    return orThrow(queries.ask(new FindConfirmedProfileQuery(jobSeekerId)));
  }

  @Override
  public List<ParseDecisionDto> findParseDecisions(JobSeekerId jobSeekerId, UUID resumeId) {
    return orThrow(queries.ask(new FindParseDecisionsQuery(jobSeekerId, resumeId)));
  }

  static <T> T orThrow(Result<T> r) {
    if (r.isFailure()) {
      throw new IllegalStateException(r.error().code() + ": " + r.error().message());
    }
    return r.value();
  }
}
