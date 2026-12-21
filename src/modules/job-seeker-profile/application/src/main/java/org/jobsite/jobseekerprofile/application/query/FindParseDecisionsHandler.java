package org.jobsite.jobseekerprofile.application.query;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.api.ParseDecisionDto;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.Resume;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** Handles {@link FindParseDecisionsQuery}. */
public final class FindParseDecisionsHandler
    implements QueryHandler<FindParseDecisionsQuery, List<ParseDecisionDto>> {

  private final JobSeekerRepository seekers;

  public FindParseDecisionsHandler(JobSeekerRepository seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<FindParseDecisionsQuery> queryType() {
    return FindParseDecisionsQuery.class;
  }

  @Override
  public Result<List<ParseDecisionDto>> handle(FindParseDecisionsQuery q) {
    Optional<JobSeeker> s =
        seekers.findById(q.jobSeekerId()).filter(FindConfirmedProfileHandler::readable);
    if (s.isEmpty() || q.resumeId() == null) {
      return Result.success(List.of());
    }
    Resume current = s.get().currentResume();
    if (current == null || !current.id().value().equals(q.resumeId())) {
      return Result.success(List.of());
    }
    return Result.success(
        s.get().parseDecisions().stream()
            .filter(d -> d.resumeId().equals(current.id()))
            .map(d -> new ParseDecisionDto(d.fieldId(), d.decision().name(), d.correctedValue()))
            .toList());
  }
}
