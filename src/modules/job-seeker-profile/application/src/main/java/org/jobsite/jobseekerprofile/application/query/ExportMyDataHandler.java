package org.jobsite.jobseekerprofile.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** Handles {@link ExportMyDataQuery}. */
public final class ExportMyDataHandler
    implements QueryHandler<ExportMyDataQuery, SeekerDataExport> {

  private final JobSeekerRepository seekers;

  public ExportMyDataHandler(JobSeekerRepository seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<ExportMyDataQuery> queryType() {
    return ExportMyDataQuery.class;
  }

  @Override
  public Result<SeekerDataExport> handle(ExportMyDataQuery q) {
    Optional<JobSeeker> found = seekers.findById(q.jobSeekerId());
    if (found.isEmpty()) {
      return Result.failure(JobSeekerProfileErrors.notFound());
    }
    JobSeeker s = found.get();
    Result<Void> allowed = s.checkExportable();
    if (allowed.isFailure()) {
      return Result.failure(allowed.error());
    }
    MyProfileDto p = ProfileViews.mine(s);
    return Result.success(
        new SeekerDataExport(
            s.id(), p.firstName(), p.lastName(), p.email(), p.mobile(), s.gender(), p));
  }
}
