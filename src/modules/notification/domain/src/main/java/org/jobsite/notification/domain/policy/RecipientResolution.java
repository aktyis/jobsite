package org.jobsite.notification.domain.policy;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.JobInfo;
import org.jobsite.notification.domain.policy.NotificationCatalog.Audience;
import org.jobsite.notification.domain.port.EmployerRecipientsPort;
import org.jobsite.notification.domain.port.JobInfoPort;

/**
 * Who receives a notification: one seeker or user, the members of an employer or of a job's owner.
 */
public final class RecipientResolution {

  private final EmployerRecipientsPort employers;
  private final JobInfoPort jobs;

  public RecipientResolution(EmployerRecipientsPort employers, JobInfoPort jobs) {
    this.employers = employers;
    this.jobs = jobs;
  }

  /** The recipients; a port outage is a UNAVAILABLE failure, missing data an empty list. */
  public Result<List<UserAccountId>> resolve(Audience audience, EventFacts facts) {
    return switch (audience) {
      case SEEKER -> Result.success(seeker(facts.seeker()));
      case USER -> Result.success(facts.user() == null ? List.of() : List.of(facts.user()));
      case EMPLOYER -> members(facts.employer());
      case JOB_OWNER -> jobOwner(facts);
    };
  }

  private static List<UserAccountId> seeker(JobSeekerId seeker) {
    return seeker == null ? List.of() : List.of(new UserAccountId(seeker.value()));
  }

  private Result<List<UserAccountId>> members(EmployerId employer) {
    if (employer == null) {
      return Result.success(List.of());
    }
    return employers.memberAccounts(employer);
  }

  private Result<List<UserAccountId>> jobOwner(EventFacts facts) {
    if (facts.job() == null) {
      return Result.success(List.of());
    }
    Result<Optional<JobInfo>> job = jobs.find(facts.job());
    if (job.isFailure()) {
      return Result.failure(job.error());
    }
    if (job.value().isEmpty() || job.value().get().employerId() == null) {
      return Result.success(List.of());
    }
    return members(job.value().get().employerId());
  }
}
