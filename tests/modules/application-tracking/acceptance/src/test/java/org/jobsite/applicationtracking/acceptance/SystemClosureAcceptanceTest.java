package org.jobsite.applicationtracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.applicationtracking.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import org.jobsite.applicationtracking.acceptance.support.ApplicationTrackingHarness;
import org.jobsite.applicationtracking.application.query.GetMyApplication;
import org.jobsite.applicationtracking.application.query.SeekerApplicationDetail;
import org.jobsite.applicationtracking.contracts.events.ApplicationStatusChanged;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.domain.model.ClosureReason;
import org.jobsite.applicationtracking.domain.model.PendingJobClosure;
import org.jobsite.applicationtracking.domain.model.StatusActorType;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S4: system closure on {@code JobExpired} (#26) and {@code JobSuspended} (#28) (AC-BC13-07,
 * 12; T-BC13-A13, A14, A22). AC-BC13-12 closes in {@link SeekerPurgeAcceptanceTest} (the subscriber
 * registry, I10).
 */
@Tag("BC-13")
class SystemClosureAcceptanceTest {

  private final ApplicationTrackingHarness h = new ApplicationTrackingHarness();
  private final EmployerId employer = h.newEmployer();
  private final JobPostingId job = h.employerJob(employer);
  private final Actor recruiter = h.recruiter(employer);
  private final JobSeekerId s1 = h.newSeeker();
  private final JobSeekerId s2 = h.newSeeker();
  private final JobSeekerId s3 = h.newSeeker();
  private ApplicationId submitted;
  private ApplicationId viewed;
  private ApplicationId shortlisted;

  /** Three applications of the job: SUBMITTED, VIEWED, SHORTLISTED; the recorded events cleared. */
  private void givenThreeApplications() {
    submitted = h.apply(s1, job);
    viewed = h.apply(s2, job);
    shortlisted = h.apply(s3, job);
    h.clock.advance(Duration.ofMinutes(1));
    h.open(viewed, recruiter);
    h.open(shortlisted, recruiter);
    h.change(shortlisted, ApplicationStatus.SHORTLISTED, recruiter);
    h.clock.advance(Duration.ofMinutes(1));
    h.events.clear();
  }

  @Test
  @DisplayName(
      "T-BC13-A13 AC-BC13-12 AC-BC13-07 #26 JobExpired registers one work item (reason JOB_EXPIRED, requestedAt = the envelope time) and changes nothing yet; the worker then closes the SUBMITTED and the VIEWED application (SYSTEM entry, no user, closureReason JOB_EXPIRED) with one #41 each, leaves the SHORTLISTED one, and removes the work item")
  void expiryClosesOpenApplications() {
    givenThreeApplications();
    EventEnvelope<JobExpired> envelope = h.jobExpiredEnvelope(job);
    h.clock.advance(Duration.ofMinutes(1));

    assertSuccess(h.deliver(ApplicationTrackingHarness.ON_JOB_EXPIRED, envelope));

    PendingJobClosure item = h.closures.of(job);
    assertThat(item.jobPostingId()).isEqualTo(job);
    assertThat(item.reason()).isEqualTo(ClosureReason.JOB_EXPIRED);
    assertThat(item.requestedAt()).isEqualTo(envelope.occurredAt());
    assertThat(h.app(submitted).status()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(h.app(viewed).status()).isEqualTo(ApplicationStatus.VIEWED);
    assertThat(h.events.events()).isEmpty();

    h.runClosure();

    assertThat(h.app(submitted).status()).isEqualTo(ApplicationStatus.CLOSED);
    assertThat(h.app(viewed).status()).isEqualTo(ApplicationStatus.CLOSED);
    assertThat(h.app(shortlisted).status()).isEqualTo(ApplicationStatus.SHORTLISTED);
    var last = h.app(viewed).statusHistory().get(h.app(viewed).statusHistory().size() - 1);
    assertThat(last.from()).isEqualTo(ApplicationStatus.VIEWED);
    assertThat(last.to()).isEqualTo(ApplicationStatus.CLOSED);
    assertThat(last.actorType()).isEqualTo(StatusActorType.SYSTEM);
    assertThat(last.actorUserAccountId()).isNull();
    assertThat(last.closureReason()).isEqualTo(ClosureReason.JOB_EXPIRED);
    assertThat(last.at()).isEqualTo(h.clock.instant());
    assertThat(h.events.events())
        .containsExactlyInAnyOrder(
            new ApplicationStatusChanged(
                submitted.value(), "SUBMITTED", "CLOSED", s1, job, employer),
            new ApplicationStatusChanged(viewed.value(), "VIEWED", "CLOSED", s2, job, employer));
    assertThat(h.closures.size()).as("work item removed").isZero();
  }

  @Test
  @DisplayName(
      "T-BC13-A13 AC-BC13-12 the closure of another job and a HIRED application of this job are untouched; the seeker sees CLOSED with reason JOB_EXPIRED in the history")
  void closureIsScopedToTheJobAndToOpenStatuses() {
    givenThreeApplications();
    JobPostingId otherJob = h.employerJob(employer);
    ApplicationId otherJobApplication = h.apply(h.newSeeker(), otherJob);
    JobSeekerId hiredSeeker = h.newSeeker();
    ApplicationId hired = h.apply(hiredSeeker, job);
    h.open(hired, recruiter);
    h.change(hired, ApplicationStatus.SHORTLISTED, recruiter);
    h.change(hired, ApplicationStatus.HIRED, recruiter);
    h.events.clear();

    h.expired(job);
    h.runClosure();

    assertThat(h.app(otherJobApplication).status()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(h.app(hired).status()).isEqualTo(ApplicationStatus.HIRED);
    SeekerApplicationDetail detail =
        assertSuccess(h.bus.ask(new GetMyApplication(submitted, h.seekerActor(s1))));
    assertThat(detail.view().status()).isEqualTo("CLOSED");
    assertThat(detail.history().get(detail.history().size() - 1).closureReason())
        .isEqualTo("JOB_EXPIRED");
    assertThat(detail.history().get(detail.history().size() - 1).actorType()).isEqualTo("SYSTEM");
  }

  @Test
  @DisplayName(
      "T-BC13-A13 AC-BC13-12 #28 JobSuspended closes the same way with closureReason JOB_SUSPENDED (this also covers admin removal, which suspends first, G-XQ-42)")
  void suspensionClosesWithItsOwnReason() {
    givenThreeApplications();

    assertSuccess(h.suspended(job));
    assertThat(h.closures.of(job).reason()).isEqualTo(ClosureReason.JOB_SUSPENDED);
    h.runClosure();

    var last = h.app(submitted).statusHistory().get(h.app(submitted).statusHistory().size() - 1);
    assertThat(h.app(submitted).status()).isEqualTo(ApplicationStatus.CLOSED);
    assertThat(h.app(viewed).status()).isEqualTo(ApplicationStatus.CLOSED);
    assertThat(h.app(shortlisted).status()).isEqualTo(ApplicationStatus.SHORTLISTED);
    assertThat(last.closureReason()).isEqualTo(ClosureReason.JOB_SUSPENDED);
    assertThat(h.published(ApplicationStatusChanged.class)).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC13-A14 AC-BC13-12 INV-BC13-10 the same #26 envelope delivered twice before the worker runs leaves one work item (primary key), and one closure per application afterwards")
  void redeliveryBeforeTheWorkerRegistersOnce() {
    givenThreeApplications();
    EventEnvelope<JobExpired> envelope = h.jobExpiredEnvelope(job);

    assertSuccess(h.deliver(ApplicationTrackingHarness.ON_JOB_EXPIRED, envelope));
    assertSuccess(h.deliver(ApplicationTrackingHarness.ON_JOB_EXPIRED, envelope));

    assertThat(h.closures.size()).isOne();
    h.runClosure();
    assertThat(h.published(ApplicationStatusChanged.class)).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC13-A14 AC-BC13-12 the same #26 delivered again after the closure (and a new #26 with a new event id): no further change, no event, and no work item is left behind")
  void redeliveryAfterTheClosureChangesNothing() {
    givenThreeApplications();
    EventEnvelope<JobExpired> envelope = h.jobExpiredEnvelope(job);
    assertSuccess(h.deliver(ApplicationTrackingHarness.ON_JOB_EXPIRED, envelope));
    h.runClosure();
    h.events.clear();
    int history = h.app(submitted).statusHistory().size();

    assertSuccess(h.deliver(ApplicationTrackingHarness.ON_JOB_EXPIRED, envelope));
    h.runClosure();
    assertSuccess(h.expired(job));
    h.runClosure();

    assertThat(h.events.events()).isEmpty();
    assertThat(h.app(submitted).statusHistory()).hasSize(history);
    assertThat(h.app(shortlisted).status()).isEqualTo(ApplicationStatus.SHORTLISTED);
    assertThat(h.closures.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC13-A13 a job without open applications: the event is a Success, the work item is removed by the worker, nothing is published")
  void jobWithoutOpenApplications() {
    assertSuccess(h.expired(job));

    h.runClosure();

    assertThat(h.closures.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC13-A13 two jobs expired before one worker tick are both closed and both work items removed")
  void severalWorkItems() {
    givenThreeApplications();
    JobPostingId second = h.employerJob(employer);
    ApplicationId onSecond = h.apply(h.newSeeker(), second);
    h.events.clear();

    h.expired(job);
    h.suspended(second);
    h.runClosure();

    assertThat(h.app(onSecond).status()).isEqualTo(ApplicationStatus.CLOSED);
    assertThat(h.app(submitted).status()).isEqualTo(ApplicationStatus.CLOSED);
    assertThat(h.closures.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC13-A22 AC-BC13-07 INV-BC13-10 INV-BC13-15 a purged VIEWED application is still closed by #28 (its status is kept for statistics); the #41 carries jobSeekerId null with jobPostingId and employerId, and the aggregate keeps its purged state")
  void purgedApplicationIsStillClosed() {
    givenThreeApplications();
    h.purgeByFixture(viewed);

    assertSuccess(h.suspended(job));
    h.runClosure();

    assertThat(h.app(viewed).status()).isEqualTo(ApplicationStatus.CLOSED);
    assertThat(h.app(viewed).purged()).isTrue();
    assertThat(h.app(viewed).jobSeekerId()).isNull();
    assertThat(h.published(ApplicationStatusChanged.class))
        .contains(
            new ApplicationStatusChanged(viewed.value(), "VIEWED", "CLOSED", null, job, employer));
  }
}
