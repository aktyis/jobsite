package org.jobsite.applicationtracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.applicationtracking.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.applicationtracking.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.applicationtracking.acceptance.support.ApplicationTrackingHarness;
import org.jobsite.applicationtracking.acceptance.support.Codes;
import org.jobsite.applicationtracking.application.ApplicationTrackingApplicationModule;
import org.jobsite.applicationtracking.application.command.ApplyToJob;
import org.jobsite.applicationtracking.application.command.ChangeApplicationStatus;
import org.jobsite.applicationtracking.application.command.OpenApplication;
import org.jobsite.applicationtracking.application.command.PurgeApplicantData;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.domain.model.StatusActorType;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S6 (SAGA): the seeker purge, the tombstone and the #46 acknowledgement (AC-BC13-12, 13, 15,
 * 17; T-BC13-A15, A26, A27, I10 (module registry); T-SAGA-AccountDeletion-17, -23).
 */
@Tag("BC-13")
class SeekerPurgeAcceptanceTest {

  private final ApplicationTrackingHarness h = new ApplicationTrackingHarness();
  private final EmployerId employer = h.newEmployer();
  private final JobPostingId j1 = h.employerJob(employer);
  private final JobPostingId j2 = h.employerJob(employer);
  private final Actor recruiter = h.recruiter(employer);
  private final JobSeekerId s = h.newSeeker();
  private final JobSeekerId bystander = h.newSeeker();
  private ApplicationId viewed;
  private ApplicationId submitted;
  private ApplicationId others;

  /** S: a VIEWED application (an employer member in its history) and a SUBMITTED one; hidden. */
  private void givenSeekerData() {
    viewed = h.apply(s, j1);
    submitted = h.apply(s, j2);
    others = h.apply(bystander, j1);
    h.clock.advance(Duration.ofMinutes(1));
    h.open(viewed, recruiter);
    h.clock.advance(Duration.ofMinutes(1));
    assertSuccess(h.deactivate(s));
    h.clock.advance(Duration.ofMinutes(1));
    h.events.clear();
  }

  private List<SeekerDataPurged> acks() {
    return h.published(SeekerDataPurged.class);
  }

  // ------------------------------------------------------------------ A15

  @Test
  @DisplayName(
      "T-BC13-A15 AC-BC13-13 INV-BC13-11 #8 anonymises both applications (no seeker, no snapshot and CV reference, no APPLICANT user id; the employer member's entry, status, times, job, employer and history length kept), deletes the snapshot bodies and the visibility row of S, writes the tombstone, leaves the bystander alone, and publishes exactly one SeekerDataPurged(S, APP, now) and nothing else")
  void accountDeletionAnonymises() {
    givenSeekerData();
    int viewedHistory = h.app(viewed).statusHistory().size();
    var viewedSubmittedAt = h.app(viewed).submittedAt();
    UserAccountId member = recruiter.userAccountId();

    long locksBefore = h.seekerLock.lockCount(s);

    assertSuccess(h.purge(s));

    for (ApplicationId id : List.of(viewed, submitted)) {
      Application a = h.app(id);
      assertThat(a.jobSeekerId()).as("seeker reference").isNull();
      assertThat(a.purged()).isTrue();
      assertThat(a.submittedProfile().resumeDocumentId()).as("CV reference").isNull();
      assertThat(a.submittedProfile().snapshotId()).as("snapshot id").isNull();
      assertThat(h.snapshots.has(id)).as("snapshot body").isFalse();
      assertThat(a.statusHistory())
          .filteredOn(c -> c.actorType() == StatusActorType.APPLICANT)
          .isNotEmpty()
          .allSatisfy(c -> assertThat(c.actorUserAccountId()).isNull());
      assertThat(a.employerId()).isEqualTo(employer);
      assertThat(a.jobSummary().title()).isNotBlank();
    }
    assertThat(h.app(viewed).jobPostingId()).isEqualTo(j1);
    assertThat(h.app(submitted).jobPostingId()).isEqualTo(j2);
    assertThat(h.app(viewed).status()).isEqualTo(ApplicationStatus.VIEWED);
    assertThat(h.app(viewed).submittedAt()).isEqualTo(viewedSubmittedAt);
    assertThat(h.app(viewed).statusHistory()).hasSize(viewedHistory);
    assertThat(h.app(viewed).statusHistory())
        .filteredOn(c -> c.actorType() == StatusActorType.EMPLOYER_MEMBER)
        .extracting(c -> c.actorUserAccountId())
        .containsExactly(member);
    assertThat(h.app(submitted).status()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(h.visibility.find(s)).as("visibility row").isEmpty();
    assertThat(h.purged.isPurged(s)).isTrue();
    assertThat(h.purged.purgedAt(s)).isEqualTo(h.clock.instant());
    assertThat(h.app(others).jobSeekerId()).isEqualTo(bystander);
    assertThat(h.app(others).purged()).isFalse();
    assertThat(h.snapshots.has(others)).isTrue();
    assertThat(h.events.events())
        .containsExactly(new SeekerDataPurged(s, PurgeContext.APP, h.clock.instant()));
    // slice plan rule 11: the purge takes the seeker lock once (seeding locked it before)
    assertThat(h.seekerLock.lockCount(s)).isEqualTo(locksBefore + 1);
  }

  @Test
  @DisplayName(
      "T-BC13-A15 AC-BC13-15 INV-BC13-13 purged applications are invisible to the employer: absent from the list, and open and a status change are APPLICATION_TRACKING_NOT_FOUND (404); the bystander's application is still listed")
  void purgedApplicationsAreHiddenFromTheEmployer() {
    givenSeekerData();
    assertSuccess(h.reactivate(s));
    assertThat(h.employerListIds(recruiter, null))
        .as("visible before the purge")
        .contains(viewed.value(), submitted.value(), others.value());

    assertSuccess(h.purge(s));

    assertThat(h.employerListIds(recruiter, null)).containsExactly(others.value());
    assertFailure(
        h.bus.send(new OpenApplication(viewed, recruiter)), Codes.NOT_FOUND, ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(new ChangeApplicationStatus(submitted, ApplicationStatus.REJECTED, recruiter)),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "T-BC13-A15 AC-BC13-13 a second #8 for S with a new eventId is a Success: one more acknowledgement, no change of the data (BC-04 re-publishes #8 when STALLED, G-XQ-18)")
  void repeatedDeletionIsAcknowledgedAgain() {
    givenSeekerData();
    assertSuccess(h.purge(s));
    int history = h.app(viewed).statusHistory().size();
    h.clock.advance(Duration.ofMinutes(5));

    assertSuccess(h.purge(s));

    assertThat(acks()).hasSize(2);
    assertThat(acks().get(1).purgedAt()).isEqualTo(h.clock.instant());
    assertThat(h.app(viewed).statusHistory()).hasSize(history);
    assertThat(h.app(viewed).jobSeekerId()).isNull();
    assertThat(h.applications.size()).isEqualTo(3);
    assertThat(h.events.events()).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC13-A15 INV-BC13-11 the PurgeApplicantData command returns Success(number of applications anonymised) and publishes nothing itself (the #46 is built by the subscriber, R10); for an unknown seeker it is Success(0) and the tombstone is still written")
  void purgeCommandCountsAndPublishesNothing() {
    givenSeekerData();

    int purgedCount = assertSuccess(h.bus.send(new PurgeApplicantData(s, h.clock.instant())));
    JobSeekerId stranger = h.newSeeker();
    int unknown = assertSuccess(h.bus.send(new PurgeApplicantData(stranger, h.clock.instant())));

    assertThat(purgedCount).isEqualTo(2);
    assertThat(unknown).isZero();
    assertThat(h.events.events()).isEmpty();
    assertThat(h.purged.isPurged(s)).isTrue();
    assertThat(h.purged.isPurged(stranger)).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC13-A15 INV-BC13-12 when the #46 publisher fails, the delivery throws and the stores are restored (no tombstone, snapshots and the visibility row still there, no acknowledgement); after healing the retry purges (the atomicity of the aggregates is proven by the integration test)")
  void publisherFailureRollsBackTheStores() {
    givenSeekerData();
    h.publisher.failOn(SeekerDataPurged.class);

    assertThatThrownBy(() -> h.purge(s)).isInstanceOf(IllegalStateException.class);

    assertThat(h.purged.isPurged(s)).isFalse();
    assertThat(h.snapshots.has(viewed)).isTrue();
    assertThat(h.snapshots.has(submitted)).isTrue();
    assertThat(h.visibility.isHidden(s)).isTrue();
    assertThat(acks()).isEmpty();

    // aggregates are mutated in place and not restored by the harness (trace, risks): the retry
    // is asserted on what the package promises, the tombstone and exactly one acknowledgement;
    // the retry's snapshot deletion is proven against the real database in SeekerPurgeIT
    h.publisher.heal();
    assertSuccess(h.purge(s));
    assertThat(h.purged.isPurged(s)).isTrue();
    assertThat(acks()).hasSize(1);
  }

  // ------------------------------------------------------------------ A26

  @Test
  @DisplayName(
      "T-BC13-A26 T-SAGA-AccountDeletion-23 AC-BC13-17 INV-BC13-17 after the purge ApplyToJob by S is APPLICATION_TRACKING_NOT_FOUND (404 NOT_FOUND): no application row, no snapshot, no #40")
  void applyAfterThePurgeIsNotFound() {
    givenSeekerData();
    assertSuccess(h.purge(s));
    JobPostingId fresh = h.employerJob(employer);
    h.events.clear();
    int applications = h.applications.size();
    int snapshots = h.snapshots.size();

    assertFailure(
        h.bus.send(new ApplyToJob(fresh, h.seekerActor(s))), Codes.NOT_FOUND, ErrorKind.NOT_FOUND);

    assertThat(h.applications.size()).isEqualTo(applications);
    assertThat(h.snapshots.size()).isEqualTo(snapshots);
    assertThat(h.published(JobApplied.class)).isEmpty();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC13-A26 T-SAGA-AccountDeletion-23 the tombstone is checked before anything else: a tombstoned seeker applying to an unknown job gets APPLICATION_TRACKING_NOT_FOUND, not _JOB_NOT_FOUND, and the job port is not asked")
  void tombstoneIsCheckedFirst() {
    h.purged.markPurged(s, h.clock.instant());
    int jobCalls = h.jobs.calls();
    int profileCalls = h.profiles.calls();

    assertFailure(
        h.bus.send(new ApplyToJob(h.newJob(), h.seekerActor(s))),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);

    assertThat(h.jobs.calls()).isEqualTo(jobCalls);
    assertThat(h.profiles.calls()).isEqualTo(profileCalls);
    assertThat(h.seekerLock.lockCount(s)).isOne();
  }

  // ------------------------------------------------------------------ A27

  @Test
  @DisplayName(
      "T-BC13-A27 T-SAGA-AccountDeletion-17 AC-BC13-17 R-SAGA-2 a tombstoned S: a #8 with a new eventId is a Success with exactly one #46 (APP) and no other change; a late #9 and a late #48 are Successes that write no applicant_visibility row")
  void tombstonedSeekerIsAcknowledgedAndLateEventsAreNoOps() {
    givenSeekerData();
    assertSuccess(h.purge(s));
    h.events.clear();
    h.clock.advance(Duration.ofMinutes(5));
    int applications = h.applications.size();
    int snapshots = h.snapshots.size();

    assertSuccess(h.purge(s));
    assertSuccess(h.deactivate(s));
    h.clock.advance(Duration.ofMinutes(1));
    assertSuccess(h.reactivate(s));

    assertThat(acks()).hasSize(1);
    assertThat(acks().get(0).jobSeekerId()).isEqualTo(s);
    assertThat(acks().get(0).context()).isEqualTo(PurgeContext.APP);
    assertThat(h.events.events()).hasSize(1);
    assertThat(h.applications.size()).isEqualTo(applications);
    assertThat(h.snapshots.size()).isEqualTo(snapshots);
    assertThat(h.visibility.find(s)).isEmpty();
    assertThat(h.visibility.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC13-A27 T-SAGA-AccountDeletion-17 AC-BC13-17 a seeker BC-13 never knew: #8 is a Success with exactly one #46 (APP) and writes the tombstone; a late #9 then writes no applicant_visibility row")
  void unknownSeekerIsAcknowledged() {
    JobSeekerId stranger = h.newSeeker();

    assertSuccess(h.purge(stranger));

    assertThat(acks()).hasSize(1);
    assertThat(acks().get(0))
        .isEqualTo(new SeekerDataPurged(stranger, PurgeContext.APP, h.clock.instant()));
    assertThat(h.events.events()).hasSize(1);
    assertThat(h.purged.isPurged(stranger)).isTrue();
    assertThat(h.applications.size()).isZero();

    assertSuccess(h.deactivate(stranger));
    assertThat(h.visibility.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC13-A27 INV-BC13-17 guard completeness: for a tombstoned seeker every seeker-keyed handler (ApplyToJob, #9, #48) is a no-op that stores nothing; ApplyToJob is the only one that answers a Failure")
  void noSeekerKeyedHandlerWritesAfterTheTombstone() {
    h.purged.markPurged(s, h.clock.instant());
    h.profile(s, h.newDocument());

    assertFailure(
        h.bus.send(new ApplyToJob(j1, h.seekerActor(s))), Codes.NOT_FOUND, ErrorKind.NOT_FOUND);
    assertSuccess(h.deactivate(s));
    assertSuccess(h.reactivate(s));

    assertThat(h.applications.size()).isZero();
    assertThat(h.snapshots.size()).isZero();
    assertThat(h.visibility.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  // ------------------------------------------------------------------ I10 (module registry)

  @Test
  @DisplayName(
      "T-BC13-I10 AC-BC13-12 the module subscribes to #8, #9, #26, #28 and #48 with the handler names of package §8.2, and to nothing else; in particular there is no handler for JobArchived (#27, G-XQ-42)")
  void subscriberRegistry() {
    List<IntegrationEventHandler<?>> handlers =
        ApplicationTrackingApplicationModule.handlers(h.deps).eventHandlers();

    assertThat(handlers.stream().map(IntegrationEventHandler::name).collect(Collectors.toSet()))
        .isEqualTo(
            Set.of(
                "application-tracking.OnAccountDeletionRequested",
                "application-tracking.OnJobSeekerDeactivated",
                "application-tracking.OnJobExpired",
                "application-tracking.OnJobSuspended",
                "application-tracking.OnJobSeekerReactivated"));
    assertThat(handlers).hasSize(5);
    assertThat(
            handlers.stream().map(IntegrationEventHandler::eventType).collect(Collectors.toSet()))
        .isEqualTo(
            Set.of(
                AccountDeletionRequested.class,
                JobSeekerDeactivated.class,
                JobExpired.class,
                JobSuspended.class,
                JobSeekerReactivated.class));
  }
}
