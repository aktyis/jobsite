package org.jobsite.applicationtracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.applicationtracking.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.applicationtracking.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import org.jobsite.applicationtracking.acceptance.support.ApplicationTrackingHarness;
import org.jobsite.applicationtracking.acceptance.support.Codes;
import org.jobsite.applicationtracking.application.command.ChangeApplicationStatus;
import org.jobsite.applicationtracking.application.command.OpenApplication;
import org.jobsite.applicationtracking.application.command.WithdrawApplication;
import org.jobsite.applicationtracking.application.query.GetMyApplication;
import org.jobsite.applicationtracking.contracts.events.ApplicationStatusChanged;
import org.jobsite.applicationtracking.domain.model.ApplicantVisibility;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S5: hidden applicants on {@code JobSeekerDeactivated} (#9) and {@code JobSeekerReactivated}
 * (#48) (AC-BC13-16; T-BC13-A23, A24, A25; T-SAGA-AccountDeactivationCascade-08).
 */
@Tag("BC-13")
class ApplicantVisibilityAcceptanceTest {

  private final ApplicationTrackingHarness h = new ApplicationTrackingHarness();
  private final EmployerId employer = h.newEmployer();
  private final JobPostingId j1 = h.employerJob(employer);
  private final JobPostingId j2 = h.employerJob(employer);
  private final Actor recruiter = h.recruiter(employer);
  private final JobSeekerId seeker = h.newSeeker();
  private final JobSeekerId bystander = h.newSeeker();
  private ApplicationId onJ1;
  private ApplicationId onJ2;
  private ApplicationId bystanderApplication;

  /** S has a SUBMITTED application on J1 and a VIEWED one on J2; a bystander has one on J1. */
  private void givenApplications() {
    onJ1 = h.apply(seeker, j1);
    onJ2 = h.apply(seeker, j2);
    bystanderApplication = h.apply(bystander, j1);
    h.clock.advance(Duration.ofMinutes(1));
    h.open(onJ2, recruiter);
    h.clock.advance(Duration.ofMinutes(1));
    h.events.clear();
    h.resumeLinks.clearCalls();
  }

  @Test
  @DisplayName(
      "T-BC13-A23 T-SAGA-AccountDeactivationCascade-08 AC-BC13-16 while the seeker is deactivated (#9) both applications vanish from the employer lists (per job and all), open and ChangeApplicationStatus(SHORTLISTED) are APPLICATION_TRACKING_NOT_FOUND (404), nothing is published and the CV link is never requested; the applications themselves are unchanged and one visibility row exists; the bystander stays visible")
  void deactivationHidesTheApplications() {
    givenApplications();
    h.clock.advance(Duration.ofMinutes(1));

    assertSuccess(h.deactivate(seeker));

    assertThat(h.employerListIds(recruiter, null)).containsExactly(bystanderApplication.value());
    assertThat(h.employerListIds(recruiter, j1)).containsExactly(bystanderApplication.value());
    assertThat(h.employerListIds(recruiter, j2)).isEmpty();
    assertFailure(
        h.bus.send(new OpenApplication(onJ1, recruiter)), Codes.NOT_FOUND, ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(new OpenApplication(onJ2, recruiter)), Codes.NOT_FOUND, ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(new ChangeApplicationStatus(onJ2, ApplicationStatus.SHORTLISTED, recruiter)),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);
    assertThat(h.events.events()).isEmpty();
    assertThat(h.resumeLinks.calls()).isEmpty();
    assertThat(h.app(onJ1).status()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(h.app(onJ2).status()).isEqualTo(ApplicationStatus.VIEWED);
    assertThat(h.app(onJ2).statusHistory()).hasSize(2);
    assertThat(h.visibility.size()).as("one row per seeker, not per application").isOne();
    assertThat(h.visibility.isHidden(seeker)).isTrue();
    assertThat(h.visibility.isHidden(bystander)).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC13-A23 T-SAGA-AccountDeactivationCascade-08 AC-BC13-16 after #48 both applications are in the lists again and ChangeApplicationStatus works (VIEWED to SHORTLISTED, one #41); still one visibility row, now hidden = false")
  void reactivationRestoresVisibility() {
    givenApplications();
    h.clock.advance(Duration.ofMinutes(1));
    assertSuccess(h.deactivate(seeker));
    h.clock.advance(Duration.ofMinutes(1));

    assertSuccess(h.reactivate(seeker));

    assertThat(h.employerListIds(recruiter, null))
        .containsExactlyInAnyOrder(onJ1.value(), onJ2.value(), bystanderApplication.value());
    assertSuccess(h.bus.send(new OpenApplication(onJ1, recruiter)));
    assertSuccess(
        h.bus.send(new ChangeApplicationStatus(onJ2, ApplicationStatus.SHORTLISTED, recruiter)));
    assertThat(h.app(onJ2).status()).isEqualTo(ApplicationStatus.SHORTLISTED);
    assertThat(h.published(ApplicationStatusChanged.class))
        .extracting(e -> e.oldStatus() + ">" + e.newStatus())
        .containsExactlyInAnyOrder("SUBMITTED>VIEWED", "VIEWED>SHORTLISTED");
    assertThat(h.visibility.size()).isOne();
    assertThat(h.visibility.isHidden(seeker)).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC13-A24 AC-BC13-16 INV-BC13-16 state-based guard: a #48 stamped t1 earlier than the #9 at t2 (a late delivery) leaves the seeker hidden with changed_at = t2, and the #9 delivered a second time changes nothing")
  void lateReactivationIsIgnored() {
    givenApplications();
    Instant t1 = h.clock.instant();
    EventEnvelope<JobSeekerReactivated> late =
        h.envelopeAt(t1, new JobSeekerReactivated(seeker, false, t1));
    h.clock.advance(Duration.ofMinutes(10));
    Instant t2 = h.clock.instant();
    EventEnvelope<JobSeekerDeactivated> hide = h.deactivatedEnvelope(seeker);
    assertSuccess(h.deliver(ApplicationTrackingHarness.ON_DEACTIVATED, hide));

    assertSuccess(h.deliver(ApplicationTrackingHarness.ON_REACTIVATED, late));
    assertSuccess(h.deliver(ApplicationTrackingHarness.ON_DEACTIVATED, hide));

    assertThat(h.visibility.isHidden(seeker)).isTrue();
    assertThat(h.visibility.find(seeker)).contains(new ApplicantVisibility(seeker, true, t2));
    assertThat(h.employerListIds(recruiter, null)).containsExactly(bystanderApplication.value());
  }

  @Test
  @DisplayName(
      "T-BC13-A24 INV-BC13-16 Q-BC13-P13 the guard compares the envelope time, not the payload: a #48 whose envelope is older than changed_at is ignored even when its reactivatedAt field is newer")
  void guardUsesTheEnvelopeTime() {
    givenApplications();
    Instant older = h.clock.instant();
    h.clock.advance(Duration.ofMinutes(10));
    EventEnvelope<JobSeekerDeactivated> hide = h.deactivatedEnvelope(seeker);
    assertSuccess(h.deliver(ApplicationTrackingHarness.ON_DEACTIVATED, hide));
    EventEnvelope<JobSeekerReactivated> stale =
        h.envelopeAt(
            older, new JobSeekerReactivated(seeker, false, older.plus(Duration.ofDays(1))));

    assertSuccess(h.deliver(ApplicationTrackingHarness.ON_REACTIVATED, stale));

    assertThat(h.visibility.isHidden(seeker)).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC13-A24 boundary of the guard: an event stamped exactly changed_at is ignored (equal = ignored), one stamped a second later is applied; the same holds for #9 against a later #48")
  void equalTimestampIsIgnored() {
    givenApplications();
    Instant t = h.clock.instant();
    assertSuccess(h.deactivate(seeker));

    assertSuccess(h.reactivate(seeker));
    assertThat(h.visibility.isHidden(seeker)).as("#48 at the same instant").isTrue();

    h.clock.advance(Duration.ofSeconds(1));
    assertSuccess(h.reactivate(seeker));
    assertThat(h.visibility.find(seeker))
        .contains(new ApplicantVisibility(seeker, false, h.clock.instant()));

    assertSuccess(h.deactivate(seeker));
    assertThat(h.visibility.isHidden(seeker)).as("#9 at the same instant").isFalse();

    h.clock.advance(Duration.ofSeconds(1));
    assertSuccess(h.deactivate(seeker));
    assertThat(h.visibility.find(seeker))
        .contains(new ApplicantVisibility(seeker, true, h.clock.instant()));
    assertThat(h.clock.instant()).isEqualTo(t.plusSeconds(2));
  }

  @Test
  @DisplayName(
      "T-BC13-A24 a #48 for a seeker who was never hidden is a Success without a row being written to the applications; the lists are unchanged")
  void reactivationOfAVisibleSeekerIsHarmless() {
    givenApplications();

    assertSuccess(h.reactivate(seeker));

    assertThat(h.employerListIds(recruiter, null))
        .containsExactlyInAnyOrder(onJ1.value(), onJ2.value(), bystanderApplication.value());
    assertThat(h.app(onJ1).status()).isEqualTo(ApplicationStatus.SUBMITTED);
  }

  @Test
  @DisplayName(
      "T-BC13-A25 AC-BC13-16 INV-BC13-16 system closure and the seeker's own side are unaffected by hiding: with S hidden, #28 for J1 and the worker close S's SUBMITTED application (a #41 with S's id is published), S still reads it with GetMyApplication, still lists both and can still withdraw the other; the employer still sees none of them")
  void hiddenSeekerIsStillClosedAndStillSeesOwnApplications() {
    givenApplications();
    h.clock.advance(Duration.ofMinutes(1));
    assertSuccess(h.deactivate(seeker));
    h.clock.advance(Duration.ofMinutes(1));

    assertSuccess(h.suspended(j1));
    h.runClosure();

    assertThat(h.app(onJ1).status()).isEqualTo(ApplicationStatus.CLOSED);
    assertThat(h.published(ApplicationStatusChanged.class))
        .contains(
            new ApplicationStatusChanged(
                onJ1.value(), "SUBMITTED", "CLOSED", seeker, j1, employer));
    var detail = assertSuccess(h.bus.ask(new GetMyApplication(onJ1, h.seekerActor(seeker))));
    assertThat(detail.view().status()).isEqualTo("CLOSED");
    assertThat(h.myApplications(seeker)).hasSize(2);
    assertSuccess(h.bus.send(new WithdrawApplication(onJ2, h.seekerActor(seeker))));
    assertThat(h.app(onJ2).status()).isEqualTo(ApplicationStatus.WITHDRAWN);
    assertThat(h.employerListIds(recruiter, null)).containsExactly(bystanderApplication.value());
  }
}
