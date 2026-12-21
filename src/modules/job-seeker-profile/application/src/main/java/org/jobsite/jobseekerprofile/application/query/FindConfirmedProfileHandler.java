package org.jobsite.jobseekerprofile.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.api.ConfirmedSeekerProfile;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** Handles {@link FindConfirmedProfileQuery}. */
public final class FindConfirmedProfileHandler
    implements QueryHandler<FindConfirmedProfileQuery, Optional<ConfirmedSeekerProfile>> {

  private final JobSeekerRepository seekers;

  public FindConfirmedProfileHandler(JobSeekerRepository seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<FindConfirmedProfileQuery> queryType() {
    return FindConfirmedProfileQuery.class;
  }

  @Override
  public Result<Optional<ConfirmedSeekerProfile>> handle(FindConfirmedProfileQuery q) {
    return Result.success(
        seekers
            .findById(q.jobSeekerId())
            .filter(FindConfirmedProfileHandler::readable)
            .map(ProfileViews::confirmed));
  }

  /** The purge guard (Saga §2.5 item 4): nothing once the deletion is requested. */
  static boolean readable(JobSeeker s) {
    return s.accountStatus() != AccountStatus.DELETION_REQUESTED
        && s.accountStatus() != AccountStatus.DELETED;
  }
}
