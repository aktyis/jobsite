package org.jobsite.applicationtracking.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jobsite.applicationtracking.domain.event.ApplicationStatusChangedDomainEvent;
import org.jobsite.applicationtracking.domain.event.ApplicationSubmitted;
import org.jobsite.applicationtracking.domain.event.CandidateHiredDomainEvent;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * A job seeker's submission to one job posting (package section 5.1). The employer and the seeker
 * act through methods that return a {@link Result}; the system closes and the purge anonymises.
 * Methods receive {@code Instant now}; the aggregate never reads a clock.
 */
public final class Application extends AggregateRoot<ApplicationId> {

  private JobSeekerId jobSeekerId;
  private final JobPostingId jobPostingId;
  private final EmployerId employerId;
  private ProfileSnapshotRef submittedProfile;
  private final JobSummary jobSummary;
  private ApplicationStatus status;
  private final Instant submittedAt;
  private Instant lastStatusChangeAt;
  private final List<StatusChange> history;
  private boolean purged;

  private Application(
      ApplicationId id,
      long version,
      JobSeekerId jobSeekerId,
      JobPostingId jobPostingId,
      EmployerId employerId,
      ProfileSnapshotRef submittedProfile,
      JobSummary jobSummary,
      ApplicationStatus status,
      Instant submittedAt,
      Instant lastStatusChangeAt,
      List<StatusChange> history,
      boolean purged) {
    super(id, version);
    this.jobSeekerId = jobSeekerId;
    this.jobPostingId = Objects.requireNonNull(jobPostingId, "jobPostingId");
    this.employerId = Objects.requireNonNull(employerId, "employerId");
    this.submittedProfile = Objects.requireNonNull(submittedProfile, "submittedProfile");
    this.jobSummary = Objects.requireNonNull(jobSummary, "jobSummary");
    this.status = Objects.requireNonNull(status, "status");
    this.submittedAt = Objects.requireNonNull(submittedAt, "submittedAt");
    this.lastStatusChangeAt = Objects.requireNonNull(lastStatusChangeAt, "lastStatusChangeAt");
    this.history = new ArrayList<>(history);
    this.purged = purged;
  }

  /**
   * A new application: SUBMITTED, history entry 1 by the applicant, {@code ApplicationSubmitted}.
   */
  public static Application submit(
      ApplicationId id,
      JobSeekerId seeker,
      JobPostingId job,
      EmployerId employer,
      ProfileSnapshotRef snapshot,
      JobSummary summary,
      UserAccountId by,
      Instant now) {
    Objects.requireNonNull(seeker, "seeker");
    Objects.requireNonNull(by, "by");
    Objects.requireNonNull(now, "now");
    Application a =
        new Application(
            id,
            0L,
            seeker,
            job,
            employer,
            snapshot,
            summary,
            ApplicationStatus.SUBMITTED,
            now,
            now,
            List.of(
                new StatusChange(
                    1,
                    null,
                    ApplicationStatus.SUBMITTED,
                    StatusActorType.APPLICANT,
                    by,
                    null,
                    now)),
            false);
    a.raise(new ApplicationSubmitted(id, seeker, job, employer, now));
    return a;
  }

  /** Rebuilds a stored application; no event, no validation of the stored state. */
  public static Application rehydrate(
      ApplicationId id,
      long version,
      JobSeekerId jobSeekerId,
      JobPostingId jobPostingId,
      EmployerId employerId,
      ProfileSnapshotRef submittedProfile,
      JobSummary jobSummary,
      ApplicationStatus status,
      Instant submittedAt,
      Instant lastStatusChangeAt,
      List<StatusChange> history,
      boolean purged) {
    return new Application(
        id,
        version,
        jobSeekerId,
        jobPostingId,
        employerId,
        submittedProfile,
        jobSummary,
        status,
        submittedAt,
        lastStatusChangeAt,
        history,
        purged);
  }

  // ---------------------------------------------------------------- employer side

  /**
   * The employer opens the application: SUBMITTED becomes VIEWED; any other status is a success
   * without a change (idempotent open).
   */
  public Result<Void> open(EmployerId actingEmployer, UserAccountId by, Instant now) {
    if (!isVisibleTo(actingEmployer)) {
      return Result.failure(ApplicationTrackingErrors.notFound());
    }
    if (status != ApplicationStatus.SUBMITTED) {
      return Result.success();
    }
    transition(ApplicationStatus.VIEWED, StatusActorType.EMPLOYER_MEMBER, by, null, now);
    return Result.success();
  }

  /** The employer moves the application to VIEWED, SHORTLISTED, HIRED or REJECTED. */
  public Result<Void> moveTo(
      ApplicationStatus target, EmployerId actingEmployer, UserAccountId by, Instant now) {
    if (!isVisibleTo(actingEmployer)) {
      return Result.failure(ApplicationTrackingErrors.notFound());
    }
    if (!target.isEmployerTarget()) {
      return Result.failure(ApplicationTrackingErrors.invalidTargetStatus());
    }
    if (!status.canMoveTo(target, StatusActorType.EMPLOYER_MEMBER)) {
      return Result.failure(ApplicationTrackingErrors.invalidTransition());
    }
    transition(target, StatusActorType.EMPLOYER_MEMBER, by, null, now);
    if (target == ApplicationStatus.HIRED) {
      raise(new CandidateHiredDomainEvent(id(), jobSeekerId, jobPostingId, now));
    }
    return Result.success();
  }

  private boolean isVisibleTo(EmployerId actingEmployer) {
    return employerId.equals(actingEmployer) && !purged;
  }

  // ---------------------------------------------------------------- applicant side

  /** The applicant withdraws from SUBMITTED or VIEWED. */
  public Result<Void> withdraw(JobSeekerId actingSeeker, UserAccountId by, Instant now) {
    if (jobSeekerId == null || !jobSeekerId.equals(actingSeeker)) {
      return Result.failure(ApplicationTrackingErrors.notFound());
    }
    if (!status.canMoveTo(ApplicationStatus.WITHDRAWN, StatusActorType.APPLICANT)) {
      return Result.failure(ApplicationTrackingErrors.invalidTransition());
    }
    transition(ApplicationStatus.WITHDRAWN, StatusActorType.APPLICANT, by, null, now);
    return Result.success();
  }

  // ---------------------------------------------------------------- system side

  /**
   * The system closes a SUBMITTED or VIEWED application (also a purged one); any other status is a
   * success without a change, so a redelivered job event does nothing.
   */
  public Result<Void> close(ClosureReason reason, Instant now) {
    Objects.requireNonNull(reason, "reason");
    if (!status.isOpen()) {
      return Result.success();
    }
    transition(ApplicationStatus.CLOSED, StatusActorType.SYSTEM, null, reason, now);
    return Result.success();
  }

  /**
   * Removes everything that points to the seeker (INV-BC13-11): seeker id, snapshot and CV
   * reference, the applicant's user id in the history. Status, times, job and employer stay.
   *
   * @return {@code true} if something changed, {@code false} if it was purged already
   */
  public boolean purgeApplicantData(Instant now) {
    Objects.requireNonNull(now, "now");
    if (purged) {
      return false;
    }
    jobSeekerId = null;
    purged = true;
    submittedProfile = ProfileSnapshotRef.cleared();
    history.replaceAll(StatusChange::withoutApplicant);
    return true;
  }

  private void transition(
      ApplicationStatus to,
      StatusActorType actor,
      UserAccountId by,
      ClosureReason reason,
      Instant now) {
    Objects.requireNonNull(now, "now");
    ApplicationStatus from = status;
    status = to;
    lastStatusChangeAt = now;
    history.add(new StatusChange(nextSequence(), from, to, actor, by, reason, now));
    raise(
        new ApplicationStatusChangedDomainEvent(
            id(), jobSeekerId, jobPostingId, employerId, from, to, now));
  }

  private int nextSequence() {
    return history.stream().mapToInt(StatusChange::sequence).max().orElse(0) + 1;
  }

  // ---------------------------------------------------------------- accessors

  /** Null only after a purge. */
  public JobSeekerId jobSeekerId() {
    return jobSeekerId;
  }

  public JobPostingId jobPostingId() {
    return jobPostingId;
  }

  public EmployerId employerId() {
    return employerId;
  }

  public ProfileSnapshotRef submittedProfile() {
    return submittedProfile;
  }

  public JobSummary jobSummary() {
    return jobSummary;
  }

  public ApplicationStatus status() {
    return status;
  }

  public Instant submittedAt() {
    return submittedAt;
  }

  public Instant lastStatusChangeAt() {
    return lastStatusChangeAt;
  }

  public List<StatusChange> statusHistory() {
    return List.copyOf(history);
  }

  public boolean purged() {
    return purged;
  }
}
