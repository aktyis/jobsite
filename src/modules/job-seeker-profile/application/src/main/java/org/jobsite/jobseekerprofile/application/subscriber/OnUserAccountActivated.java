package org.jobsite.jobseekerprofile.application.subscriber;

import java.util.Optional;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** #45: activates a SEEKER (US-05 AC6); other account types are ignored. */
public final class OnUserAccountActivated implements IntegrationEventHandler<UserAccountActivated> {

  private final JobSeekerRepository seekers;

  public OnUserAccountActivated(JobSeekerRepository seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<UserAccountActivated> eventType() {
    return UserAccountActivated.class;
  }

  @Override
  public String name() {
    return "job-seeker-profile.UserAccountActivatedHandler";
  }

  @Override
  public Result<Void> handle(EventEnvelope<UserAccountActivated> envelope) {
    UserAccountActivated e = envelope.payload();
    if (e.accountType() != AccountType.SEEKER) {
      return Result.success();
    }
    Optional<JobSeeker> seeker =
        seekers.findByIdForUpdate(JobSeekerId.forUserAccount(e.userAccountId()));
    if (seeker.isEmpty()) {
      return Result.failure(JobSeekerProfileErrors.notFoundRetry());
    }
    if (seeker.get().activate()) {
      seekers.save(seeker.get());
    }
    return Result.success();
  }
}
