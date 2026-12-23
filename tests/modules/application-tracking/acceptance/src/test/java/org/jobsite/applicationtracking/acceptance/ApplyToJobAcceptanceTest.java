package org.jobsite.applicationtracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.applicationtracking.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.applicationtracking.acceptance.support.ResultAssertions.assertSuccess;

import java.net.URI;
import java.util.List;
import org.jobsite.applicationtracking.acceptance.support.ApplicationTrackingHarness;
import org.jobsite.applicationtracking.acceptance.support.Codes;
import org.jobsite.applicationtracking.acceptance.support.Fixtures;
import org.jobsite.applicationtracking.application.command.ApplyToJob;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.domain.model.ApplyOutcome;
import org.jobsite.applicationtracking.domain.model.JobSnapshot;
import org.jobsite.applicationtracking.domain.model.PostingSource;
import org.jobsite.applicationtracking.domain.model.ProfileSnapshotBody;
import org.jobsite.applicationtracking.domain.model.SeekerProfileSnapshot;
import org.jobsite.applicationtracking.domain.model.StatusActorType;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Slice S1: {@code ApplyToJob} (US-82; AC-BC13-02, 03, 04, 05 acceptance side; T-BC13-A01 to A06).
 * AC-BC13-01 closes in {@link EmployerReviewAcceptanceTest} (the employer detail is its last read).
 */
@Tag("BC-13")
class ApplyToJobAcceptanceTest {

  private final ApplicationTrackingHarness h = new ApplicationTrackingHarness();
  private final EmployerId employer = h.newEmployer();
  private final JobPostingId job = h.employerJob(employer);
  private final JobSeekerId seeker = h.newSeeker();

  private Result<ApplyOutcome> apply(JobSeekerId s, JobPostingId j) {
    return h.bus.send(new ApplyToJob(j, h.seekerActor(s)));
  }

  private void assertNothingStored() {
    assertThat(h.applications.size()).as("applications").isZero();
    assertThat(h.snapshots.size()).as("snapshots").isZero();
    assertThat(h.events.events()).as("events").isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC13-A01 AC-BC13-03 AC-BC13-01 an ACTIVE employer job: Submitted(id); status SUBMITTED, history entry 1 (APPLICANT, from null, the seeker's user, now), the snapshot body and the CV reference D of the confirmed profile stored, the job summary captured; exactly one JobApplied (#40) with all four ids")
  void submitsWithSnapshotAndPublishesJobApplied() {
    DocumentId cv = h.newDocument();
    SeekerProfileSnapshot profile = h.profile(seeker, cv);

    Result<ApplyOutcome> r = apply(seeker, job);

    ApplyOutcome outcome = assertSuccess(r);
    assertThat(outcome).isInstanceOf(ApplyOutcome.Submitted.class);
    ApplicationId id = ((ApplyOutcome.Submitted) outcome).applicationId();
    Application a = h.app(id);
    assertThat(a.status()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(a.jobSeekerId()).isEqualTo(seeker);
    assertThat(a.jobPostingId()).isEqualTo(job);
    assertThat(a.employerId()).isEqualTo(employer);
    assertThat(a.submittedAt()).isEqualTo(h.clock.instant());
    assertThat(a.purged()).isFalse();
    assertThat(a.statusHistory()).hasSize(1);
    var first = a.statusHistory().get(0);
    assertThat(first.sequence()).isEqualTo(1);
    assertThat(first.from()).isNull();
    assertThat(first.to()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(first.actorType()).isEqualTo(StatusActorType.APPLICANT);
    assertThat(first.actorUserAccountId()).isEqualTo(new UserAccountId(seeker.value()));
    assertThat(first.at()).isEqualTo(h.clock.instant());
    assertThat(a.submittedProfile().resumeDocumentId()).isEqualTo(cv);
    assertThat(a.submittedProfile().snapshotId()).isNotNull();
    assertThat(a.submittedProfile().capturedAt()).isEqualTo(h.clock.instant());
    assertThat(a.jobSummary().title()).isEqualTo(Fixtures.JOB_TITLE);
    assertThat(a.jobSummary().titleLanguage()).isEqualTo(Language.EN);
    assertThat(a.jobSummary().employerName()).isEqualTo(Fixtures.EMPLOYER_NAME);

    ProfileSnapshotBody body = h.snapshots.findByApplication(id).orElseThrow();
    assertThat(body.id()).isEqualTo(a.submittedProfile().snapshotId());
    assertThat(body.profileJson()).isEqualTo(profile.profileJson());
    assertThat(body.profileRevision()).isEqualTo(profile.profileRevision());
    assertThat(body.capturedAt()).isEqualTo(h.clock.instant());

    assertThat(h.events.events())
        .containsExactly(new JobApplied(id.value(), seeker, job, employer));
    assertThat(h.seekerLock.lockCount(seeker)).as("seeker lock taken once").isOne();
  }

  @Test
  @DisplayName(
      "T-BC13-A01 the employer name is best effort: when BC-05 has none the application is created with employerName null")
  void employerNameIsBestEffort() {
    h.jobs.put(
        new JobSnapshot(
            job, "ACTIVE", PostingSource.EMPLOYER, h.newEmployer(), null, "Title", Language.AR));
    h.profile(seeker, h.newDocument());

    ApplicationId id = ((ApplyOutcome.Submitted) assertSuccess(apply(seeker, job))).applicationId();

    assertThat(h.app(id).jobSummary().employerName()).isNull();
    assertThat(h.app(id).jobSummary().titleLanguage()).isEqualTo(Language.AR);
  }

  @Test
  @DisplayName(
      "T-BC13-A02 AC-BC13-02 INV-BC13-01 a second application of the same seeker to the same job is APPLICATION_TRACKING_ALREADY_APPLIED (409 CONFLICT); one application, one event; another seeker and another job are free")
  void secondApplicationIsRejected() {
    h.profile(seeker, h.newDocument());
    ApplicationId first = h.apply(seeker, job);
    h.events.clear();

    assertFailure(apply(seeker, job), Codes.ALREADY_APPLIED, ErrorKind.CONFLICT);

    assertThat(h.applications.size()).isOne();
    assertThat(h.snapshots.size()).isOne();
    assertThat(h.events.events()).isEmpty();
    assertThat(h.app(first).status()).isEqualTo(ApplicationStatus.SUBMITTED);
    JobPostingId other = h.employerJob(employer);
    assertSuccess(apply(seeker, other));
    JobSeekerId another = h.newSeeker();
    h.profile(another, h.newDocument());
    assertSuccess(apply(another, job));
    assertThat(h.applications.size()).isEqualTo(3);
  }

  @Test
  @DisplayName(
      "T-BC13-A02 Q-BC13-P10 the unique pair holds in every status: after the seeker withdrew, applying again to the same job is still ALREADY_APPLIED")
  void withdrawnApplicationStillBlocksANewOne() {
    h.profile(seeker, h.newDocument());
    ApplicationId id = h.apply(seeker, job);
    h.withdraw(id, seeker);

    assertFailure(apply(seeker, job), Codes.ALREADY_APPLIED, ErrorKind.CONFLICT);

    assertThat(h.applications.size()).isOne();
  }

  @Test
  @DisplayName(
      "T-BC13-A03 AC-BC13-04 INV-BC13-03 an ACTIVE partner job answers RedirectToPartner(backlink): no application, no snapshot, no event, and the profile is not even asked for")
  void partnerJobRedirects() {
    URI backlink = Fixtures.BACKLINK;
    h.jobs.put(
        new JobSnapshot(
            job, "ACTIVE", PostingSource.PARTNER, null, backlink, "Partner job", Language.EN));
    h.profile(seeker, h.newDocument());
    int profileCalls = h.profiles.calls();

    ApplyOutcome outcome = assertSuccess(apply(seeker, job));

    assertThat(outcome).isEqualTo(new ApplyOutcome.RedirectToPartner(backlink));
    assertNothingStored();
    assertThat(h.profiles.calls()).isEqualTo(profileCalls);
  }

  @ParameterizedTest(name = "status {0}")
  @ValueSource(strings = {"PAUSED", "EXPIRED", "SUSPENDED", "ARCHIVED", "DRAFT", "UNKNOWN_STATUS"})
  @DisplayName(
      "T-BC13-A04 AC-BC13-04 INV-BC13-02 a job that is not ACTIVE is APPLICATION_TRACKING_JOB_NOT_OPEN (409 INVALID_STATE), also a partner job (BC13-Q05) and a value the adapter does not know; no event")
  void nonActiveJobIsNotOpen(String status) {
    h.profile(seeker, h.newDocument());
    h.jobs.put(
        new JobSnapshot(job, status, PostingSource.EMPLOYER, employer, null, "T", Language.EN));
    JobPostingId partner = h.newJob();
    h.jobs.put(
        new JobSnapshot(
            partner, status, PostingSource.PARTNER, null, Fixtures.BACKLINK, "T", Language.EN));

    assertFailure(apply(seeker, job), Codes.JOB_NOT_OPEN, ErrorKind.INVALID_STATE);
    assertFailure(apply(seeker, partner), Codes.JOB_NOT_OPEN, ErrorKind.INVALID_STATE);

    assertNothingStored();
  }

  @Test
  @DisplayName(
      "T-BC13-A04 Q-BC13-P08 an ACTIVE employer job without an employer id cannot take applications: JOB_NOT_OPEN, nothing stored")
  void employerJobWithoutEmployerIsNotOpen() {
    h.profile(seeker, h.newDocument());
    h.jobs.put(
        new JobSnapshot(job, "ACTIVE", PostingSource.EMPLOYER, null, null, "T", Language.EN));

    assertFailure(apply(seeker, job), Codes.JOB_NOT_OPEN, ErrorKind.INVALID_STATE);

    assertNothingStored();
  }

  @Test
  @DisplayName(
      "T-BC13-A05 an unknown job is APPLICATION_TRACKING_JOB_NOT_FOUND (404 NOT_FOUND); nothing stored")
  void unknownJob() {
    h.profile(seeker, h.newDocument());

    assertFailure(apply(seeker, h.newJob()), Codes.JOB_NOT_FOUND, ErrorKind.NOT_FOUND);

    assertNothingStored();
  }

  @Test
  @DisplayName(
      "T-BC13-A06 AC-BC13-05 a profile port that is UNAVAILABLE gives APPLICATION_TRACKING_UPSTREAM_UNAVAILABLE (503); no application, no snapshot, no event")
  void profileOutageStoresNothing() {
    h.profile(seeker, h.newDocument());
    h.profiles.outage(true);

    assertFailure(apply(seeker, job), Codes.UPSTREAM_UNAVAILABLE, ErrorKind.UNAVAILABLE);

    assertNothingStored();
    h.profiles.outage(false);
    assertSuccess(apply(seeker, job));
    assertThat(h.applications.size()).isOne();
  }

  @Test
  @DisplayName(
      "T-BC13-A06 a job port that is UNAVAILABLE also gives APPLICATION_TRACKING_UPSTREAM_UNAVAILABLE; nothing stored")
  void jobOutageStoresNothing() {
    h.profile(seeker, h.newDocument());
    h.jobs.outage(true);

    assertFailure(apply(seeker, job), Codes.UPSTREAM_UNAVAILABLE, ErrorKind.UNAVAILABLE);

    assertNothingStored();
  }

  @Test
  @DisplayName(
      "T-BC13-A06 no confirmed profile is APPLICATION_TRACKING_PROFILE_NOT_FOUND (409 INVALID_STATE); a seeker whose account is not ACTIVE is APPLICATION_TRACKING_SEEKER_NOT_ACTIVE (409 INVALID_STATE, BC13-Q08); nothing stored")
  void profileMissingOrAccountNotActive() {
    assertFailure(apply(seeker, job), Codes.PROFILE_NOT_FOUND, ErrorKind.INVALID_STATE);
    JobSeekerId deactivated = h.newSeeker();
    h.profiles.put(deactivated, new SeekerProfileSnapshot("DEACTIVATED", "{}", 1L, null));

    assertFailure(apply(deactivated, job), Codes.SEEKER_NOT_ACTIVE, ErrorKind.INVALID_STATE);

    assertNothingStored();
  }

  @Test
  @DisplayName(
      "T-BC13-A20 a profile without a CV (currentResumeDocumentId null) still submits; the snapshot has no CV reference")
  void profileWithoutResumeSubmits() {
    h.profileWithoutResume(seeker);

    ApplicationId id = h.apply(seeker, job);

    assertThat(h.app(id).submittedProfile().resumeDocumentId()).isNull();
    assertThat(h.app(id).submittedProfile().snapshotId()).isNotNull();
    assertThat(h.snapshots.has(id)).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC13-A01 NFR-39 R18 INV-BC13-14 the events carry ids only: the JobApplied record has exactly the four package components")
  void jobAppliedCarriesIdsOnly() {
    h.profile(seeker, h.newDocument());
    h.apply(seeker, job);

    assertThat(h.published(JobApplied.class)).hasSize(1);
    assertThat(
            List.of(JobApplied.class.getRecordComponents()).stream().map(c -> c.getName()).toList())
        .containsExactly("applicationId", "jobSeekerId", "jobPostingId", "employerId");
  }
}
