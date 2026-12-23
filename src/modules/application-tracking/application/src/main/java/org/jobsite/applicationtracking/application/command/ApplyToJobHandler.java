package org.jobsite.applicationtracking.application.command;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.applicationtracking.domain.model.ApplyOutcome;
import org.jobsite.applicationtracking.domain.model.DuplicateApplicationException;
import org.jobsite.applicationtracking.domain.model.Eligibility;
import org.jobsite.applicationtracking.domain.model.JobSnapshot;
import org.jobsite.applicationtracking.domain.model.SeekerProfileSnapshot;
import org.jobsite.applicationtracking.domain.policy.ApplicationEligibilityPolicy;
import org.jobsite.applicationtracking.domain.service.ApplicationFactory;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * US-82 (package section 14.1): lock the seeker, tombstone check, job, eligibility, duplicate
 * check, profile, employer name; then the application row, the snapshot body and #40 in one
 * transaction (the snapshot row references the application row, so the application goes first).
 */
public final class ApplyToJobHandler implements CommandHandler<ApplyToJob, ApplyOutcome> {

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;
  private final ApplicationEligibilityPolicy eligibility = new ApplicationEligibilityPolicy();
  private final ApplicationFactory factory = new ApplicationFactory();

  public ApplyToJobHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<ApplyToJob> commandType() {
    return ApplyToJob.class;
  }

  @Override
  public Result<ApplyOutcome> handle(ApplyToJob command) {
    JobSeekerId seeker = JobSeekerId.forUserAccount(command.actor().userAccountId());
    if (guard.blocks(seeker, "ApplyToJob")) {
      return Result.failure(ApplicationTrackingErrors.notFound());
    }
    Result<JobSnapshot> found = d.jobs().findJob(command.jobPostingId());
    if (found.isFailure()) {
      return Result.failure(found.error());
    }
    JobSnapshot job = found.value();
    Eligibility verdict = eligibility.evaluate(job);
    if (verdict instanceof Eligibility.RedirectToPartner redirect) {
      return Result.success(new ApplyOutcome.RedirectToPartner(redirect.backlinkUrl()));
    }
    if (verdict instanceof Eligibility.NotOpen) {
      return Result.failure(ApplicationTrackingErrors.jobNotOpen());
    }
    if (d.applications().existsBySeekerAndJob(seeker, job.id())) {
      return Result.failure(ApplicationTrackingErrors.alreadyApplied());
    }
    Result<SeekerProfileSnapshot> profile = d.profiles().snapshot(seeker);
    if (profile.isFailure()) {
      return Result.failure(profile.error());
    }
    if (!profile.value().isActive()) {
      return Result.failure(ApplicationTrackingErrors.seekerNotActive());
    }
    Optional<String> employerName = d.employerNames().findName(job.employerId());
    Instant now = d.clock().instant();
    UUID snapshotId = d.ids().newUuid();
    Application application =
        factory.create(
            ApplicationId.newId(d.ids()),
            seeker,
            command.actor().userAccountId(),
            job,
            profile.value(),
            employerName.orElse(null),
            snapshotId,
            now);
    try {
      d.applications().save(application);
    } catch (DuplicateApplicationException race) {
      return Result.failure(ApplicationTrackingErrors.alreadyApplied());
    }
    d.snapshots()
        .insert(
            snapshotId,
            application.id(),
            profile.value().profileJson(),
            profile.value().profileRevision(),
            now);
    ApplicationEvents.publish(d.events(), application);
    return Result.success(new ApplyOutcome.Submitted(application.id()));
  }
}
