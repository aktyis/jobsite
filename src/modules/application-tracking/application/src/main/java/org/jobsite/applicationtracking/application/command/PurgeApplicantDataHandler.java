package org.jobsite.applicationtracking.application.command;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * INV-BC13-11 and 17: anonymises every application of one seeker, deletes the snapshot bodies and
 * the visibility row, writes the tombstone. One named multi-aggregate transaction, bounded by one
 * seeker. Never a business failure: an unknown or purged seeker is {@code Success(0)}. The
 * acknowledgement (#46) is built by the subscriber, not here (R10).
 */
public final class PurgeApplicantDataHandler
    implements CommandHandler<PurgeApplicantData, Integer> {

  private final CommandDependencies d;

  public PurgeApplicantDataHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<PurgeApplicantData> commandType() {
    return PurgeApplicantData.class;
  }

  @Override
  public Result<Integer> handle(PurgeApplicantData command) {
    JobSeekerId seeker = command.jobSeekerId();
    d.seekerLock().lock(seeker);
    Instant now = d.clock().instant();
    List<Application> applications = d.applications().findBySeeker(seeker);
    for (Application application : applications) {
      application.purgeApplicantData(now);
    }
    if (!applications.isEmpty()) {
      d.applications().saveAll(applications);
      List<ApplicationId> ids = applications.stream().map(Application::id).toList();
      d.snapshots().deleteByApplications(ids);
    }
    d.visibility().delete(seeker);
    d.purgedSeekers().markPurged(seeker, now);
    return Result.success(applications.size());
  }
}
