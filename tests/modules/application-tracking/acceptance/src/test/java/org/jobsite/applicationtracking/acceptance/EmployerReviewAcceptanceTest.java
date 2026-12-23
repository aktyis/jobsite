package org.jobsite.applicationtracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.applicationtracking.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.applicationtracking.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.jobsite.applicationtracking.acceptance.support.ApplicationTrackingHarness;
import org.jobsite.applicationtracking.acceptance.support.ApplicationTrackingHarness.Seeded;
import org.jobsite.applicationtracking.acceptance.support.Codes;
import org.jobsite.applicationtracking.acceptance.support.FakeResumeLinkPort;
import org.jobsite.applicationtracking.acceptance.support.Fixtures;
import org.jobsite.applicationtracking.acceptance.support.LogCapture;
import org.jobsite.applicationtracking.application.command.ChangeApplicationStatus;
import org.jobsite.applicationtracking.application.command.OpenApplication;
import org.jobsite.applicationtracking.application.query.EmployerApplicationDetail;
import org.jobsite.applicationtracking.application.query.EmployerApplicationView;
import org.jobsite.applicationtracking.application.query.ListEmployerApplications;
import org.jobsite.applicationtracking.application.query.StatusChangeView;
import org.jobsite.applicationtracking.contracts.events.ApplicationStatusChanged;
import org.jobsite.applicationtracking.contracts.events.CandidateHired;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.domain.model.SeekerProfileSnapshot;
import org.jobsite.applicationtracking.domain.model.StatusActorType;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Slice S3: the employer's review (US-84; AC-BC13-01, 08, 09, 10, 14; T-BC13-A07 to A11, A17, A19
 * to A21).
 */
@Tag("BC-13")
class EmployerReviewAcceptanceTest {

  /** Package §5.2 table: the targets an employer may reach, per current status. */
  private static final Map<ApplicationStatus, Set<ApplicationStatus>> ALLOWED =
      Map.of(
          ApplicationStatus.SUBMITTED, Set.of(ApplicationStatus.VIEWED, ApplicationStatus.REJECTED),
          ApplicationStatus.VIEWED,
              Set.of(ApplicationStatus.SHORTLISTED, ApplicationStatus.REJECTED),
          ApplicationStatus.SHORTLISTED,
              Set.of(ApplicationStatus.HIRED, ApplicationStatus.REJECTED),
          ApplicationStatus.HIRED, Set.of(),
          ApplicationStatus.REJECTED, Set.of(),
          ApplicationStatus.WITHDRAWN, Set.of(),
          ApplicationStatus.CLOSED, Set.of());

  private final ApplicationTrackingHarness h = new ApplicationTrackingHarness();

  static Stream<Arguments> everyStatusAndTarget() {
    return Arrays.stream(ApplicationStatus.values())
        .flatMap(from -> Fixtures.TARGETS.stream().map(to -> Arguments.of(from, to)));
  }

  private Result<Void> change(ApplicationId id, ApplicationStatus target, Actor user) {
    return h.bus.send(new ChangeApplicationStatus(id, target, user));
  }

  private Result<EmployerApplicationDetail> open(ApplicationId id, Actor user) {
    return h.bus.send(new OpenApplication(id, user));
  }

  // ------------------------------------------------------------------ open (A08, A19 to A21)

  @Test
  @DisplayName(
      "T-BC13-A08 AC-BC13-07 AC-BC13-08 a member of the owning employer opens a SUBMITTED application: VIEWED, a history entry (EMPLOYER_MEMBER, the member's user, now) and one ApplicationStatusChanged (#41) SUBMITTED to VIEWED with jobSeekerId, jobPostingId and employerId set")
  void openMovesToViewed() {
    Seeded s = h.application(ApplicationStatus.SUBMITTED);

    EmployerApplicationDetail detail = assertSuccess(open(s.id(), s.recruiter()));

    var a = h.app(s.id());
    assertThat(a.status()).isEqualTo(ApplicationStatus.VIEWED);
    assertThat(detail.status()).isEqualTo("VIEWED");
    assertThat(a.statusHistory()).hasSize(2);
    var last = a.statusHistory().get(1);
    assertThat(last.from()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(last.to()).isEqualTo(ApplicationStatus.VIEWED);
    assertThat(last.actorType()).isEqualTo(StatusActorType.EMPLOYER_MEMBER);
    assertThat(last.actorUserAccountId()).isEqualTo(s.recruiter().userAccountId());
    assertThat(last.at()).isEqualTo(h.clock.instant());
    assertThat(h.events.events())
        .containsExactly(
            new ApplicationStatusChanged(
                s.id().value(), "SUBMITTED", "VIEWED", s.seeker(), s.job(), s.employer()));
  }

  @Test
  @DisplayName(
      "T-BC13-A08 T-BC13-U04 opening again, and opening a SHORTLISTED application, succeeds with the detail, changes nothing and publishes nothing (idempotent open)")
  void openIsIdempotent() {
    Seeded s = h.application(ApplicationStatus.SUBMITTED);
    assertSuccess(open(s.id(), s.recruiter()));
    h.events.clear();
    int history = h.app(s.id()).statusHistory().size();

    EmployerApplicationDetail again = assertSuccess(open(s.id(), s.recruiter()));
    h.change(s.id(), ApplicationStatus.SHORTLISTED, s.recruiter());
    h.events.clear();
    EmployerApplicationDetail shortlisted = assertSuccess(open(s.id(), s.recruiter()));

    assertThat(again.status()).isEqualTo("VIEWED");
    assertThat(shortlisted.status()).isEqualTo("SHORTLISTED");
    assertThat(h.app(s.id()).status()).isEqualTo(ApplicationStatus.SHORTLISTED);
    assertThat(h.app(s.id()).statusHistory()).hasSize(history + 1);
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC13-A09 AC-BC13-08 INV-BC13-05 a user of another employer and a user without any membership get APPLICATION_TRACKING_NOT_FOUND (404, never 403) on open and on a status change; nothing changes, no event, and the CV link is never requested")
  void foreignEmployerSeesNothing() {
    Seeded s = h.application(ApplicationStatus.SUBMITTED);
    Actor otherEmployerUser = h.recruiter(h.newEmployer());
    Actor noMembership = h.strangerEmployer();

    for (Actor intruder : List.of(otherEmployerUser, noMembership)) {
      assertFailure(open(s.id(), intruder), Codes.NOT_FOUND, ErrorKind.NOT_FOUND);
      assertFailure(
          change(s.id(), ApplicationStatus.REJECTED, intruder),
          Codes.NOT_FOUND,
          ErrorKind.NOT_FOUND);
    }

    assertThat(h.app(s.id()).status()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(h.app(s.id()).statusHistory()).hasSize(1);
    assertThat(h.events.events()).isEmpty();
    assertThat(h.resumeLinks.calls()).as("signedUrl signs any document: call it last").isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC13-A09 an unknown application id is APPLICATION_TRACKING_NOT_FOUND for open and for a status change")
  void unknownApplicationIsNotFound() {
    Seeded s = h.application(ApplicationStatus.SUBMITTED);
    ApplicationId unknown = new ApplicationId(h.newJob().value());

    assertFailure(open(unknown, s.recruiter()), Codes.NOT_FOUND, ErrorKind.NOT_FOUND);
    assertFailure(
        change(unknown, ApplicationStatus.VIEWED, s.recruiter()),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);
    assertThat(h.resumeLinks.calls()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC13-A19 AC-BC13-14 the employer detail has the frozen profile body (as stored) and a CV link requested for the snapshot's CV with a 5 minute lifetime; jobSeekerId, job title and the history are there; no component of any employer-facing record is a name, email, mobile, phone, gender or contact")
  void detailHasSnapshotAndCvLink() {
    EmployerId employer = h.newEmployer();
    JobPostingId job = h.employerJob(employer);
    JobSeekerId seeker = h.newSeeker();
    DocumentId cv = h.newDocument();
    SeekerProfileSnapshot profile = h.profile(seeker, cv);
    ApplicationId id = h.apply(seeker, job);
    Actor recruiter = h.recruiter(employer);
    h.resumeLinks.clearCalls();

    EmployerApplicationDetail detail = assertSuccess(open(id, recruiter));

    assertThat(detail.profileSnapshotJson()).isEqualTo(profile.profileJson());
    assertThat(detail.resumeUrl()).isEqualTo(Fixtures.cvUrl(cv.value().toString()));
    assertThat(h.resumeLinks.calls())
        .containsExactly(new FakeResumeLinkPort.Call(cv, Duration.ofMinutes(5)));
    assertThat(detail.applicationId()).isEqualTo(id.value());
    assertThat(detail.jobPostingId()).isEqualTo(job.value());
    assertThat(detail.jobTitle()).isEqualTo(Fixtures.JOB_TITLE);
    assertThat(detail.jobSeekerId()).isEqualTo(seeker.value());
    assertThat(detail.submittedAt()).isEqualTo(h.app(id).submittedAt());
    assertThat(detail.history())
        .extracting(StatusChangeView::to)
        .containsExactly("SUBMITTED", "VIEWED");
    for (Class<?> type :
        List.of(
            EmployerApplicationDetail.class,
            EmployerApplicationView.class,
            StatusChangeView.class)) {
      assertThat(Arrays.stream(type.getRecordComponents()).map(c -> c.getName().toLowerCase()))
          .as(type.getSimpleName())
          .noneMatch(n -> Fixtures.PERSONAL_DATA_WORDS.stream().anyMatch(n::contains));
    }
  }

  @Test
  @DisplayName(
      "T-BC13-A07 AC-BC13-01 INV-BC13-04 the snapshot is frozen: after the seeker's profile changed (new body, new CV) the employer still gets the original body and the CV of the submission")
  void laterProfileEditsDoNotChangeTheSnapshot() {
    EmployerId employer = h.newEmployer();
    JobPostingId job = h.employerJob(employer);
    JobSeekerId seeker = h.newSeeker();
    DocumentId cv = h.newDocument();
    SeekerProfileSnapshot original = h.profile(seeker, cv);
    ApplicationId id = h.apply(seeker, job);
    DocumentId newCv = h.newDocument();
    h.resumeLinks.put(newCv, Fixtures.cvUrl("replacement"));
    h.profiles.put(
        seeker,
        new SeekerProfileSnapshot("ACTIVE", Fixtures.profileJson("edited-later"), 99L, newCv));
    Actor recruiter = h.recruiter(employer);
    h.resumeLinks.clearCalls();

    EmployerApplicationDetail detail = assertSuccess(open(id, recruiter));

    assertThat(detail.profileSnapshotJson()).isEqualTo(original.profileJson());
    assertThat(detail.profileSnapshotJson()).doesNotContain("edited-later");
    assertThat(h.resumeLinks.calls())
        .extracting(FakeResumeLinkPort.Call::document)
        .containsExactly(cv);
    assertThat(h.snapshots.findByApplication(id).orElseThrow().profileRevision())
        .isEqualTo(original.profileRevision());
  }

  @Test
  @DisplayName(
      "T-BC13-A20 AC-BC13-14 a profile without a CV: the application opens, the detail has the body and resumeUrl null, and no CV link is requested")
  void noCvMeansNoLink() {
    EmployerId employer = h.newEmployer();
    JobPostingId job = h.employerJob(employer);
    JobSeekerId seeker = h.newSeeker();
    h.profileWithoutResume(seeker);
    ApplicationId id = h.apply(seeker, job);
    Actor recruiter = h.recruiter(employer);

    EmployerApplicationDetail detail = assertSuccess(open(id, recruiter));

    assertThat(detail.resumeUrl()).isNull();
    assertThat(detail.profileSnapshotJson()).isNotBlank();
    assertThat(detail.status()).isEqualTo("VIEWED");
    assertThat(h.resumeLinks.calls()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC13-A21 AC-BC13-14 BC13-Q02 the CV was deleted later (the link port has none): the open still succeeds, the application is VIEWED, the detail has the body and resumeUrl null")
  void deletedCvGivesNoLink() {
    EmployerId employer = h.newEmployer();
    JobPostingId job = h.employerJob(employer);
    JobSeekerId seeker = h.newSeeker();
    DocumentId cv = h.newDocument();
    SeekerProfileSnapshot profile = h.profile(seeker, cv);
    ApplicationId id = h.apply(seeker, job);
    h.resumeLinks.remove(cv);
    Actor recruiter = h.recruiter(employer);

    EmployerApplicationDetail detail = assertSuccess(open(id, recruiter));

    assertThat(detail.resumeUrl()).isNull();
    assertThat(detail.profileSnapshotJson()).isEqualTo(profile.profileJson());
    assertThat(h.app(id).status()).isEqualTo(ApplicationStatus.VIEWED);
    assertThat(h.resumeLinks.calls()).hasSize(1);
  }

  // ------------------------------------------------------------------ status changes (A10, A11)

  @Test
  @DisplayName(
      "T-BC13-A10 AC-BC13-09 AC-BC13-10 AC-BC13-07 VIEWED to SHORTLISTED to HIRED by a member publishes exactly #41 (VIEWED to SHORTLISTED), #41 (SHORTLISTED to HIRED), then #42 CandidateHired with hiredAt = now, in this order (BC13-Q04), each with seeker, job and employer")
  void shortlistThenHire() {
    Seeded s = h.application(ApplicationStatus.VIEWED);

    assertSuccess(change(s.id(), ApplicationStatus.SHORTLISTED, s.recruiter()));
    h.clock.advance(Duration.ofMinutes(5));
    assertSuccess(change(s.id(), ApplicationStatus.HIRED, s.recruiter()));

    assertThat(h.app(s.id()).status()).isEqualTo(ApplicationStatus.HIRED);
    List<IntegrationEvent> events = h.events.events();
    assertThat(events)
        .containsExactly(
            new ApplicationStatusChanged(
                s.id().value(), "VIEWED", "SHORTLISTED", s.seeker(), s.job(), s.employer()),
            new ApplicationStatusChanged(
                s.id().value(), "SHORTLISTED", "HIRED", s.seeker(), s.job(), s.employer()),
            new CandidateHired(s.id().value(), s.seeker(), s.job(), h.clock.instant()));
    assertThat(h.app(s.id()).statusHistory())
        .extracting(c -> c.from() + ">" + c.to() + ">" + c.actorType())
        .containsExactly(
            "null>SUBMITTED>APPLICANT",
            "SUBMITTED>VIEWED>EMPLOYER_MEMBER",
            "VIEWED>SHORTLISTED>EMPLOYER_MEMBER",
            "SHORTLISTED>HIRED>EMPLOYER_MEMBER");
  }

  @ParameterizedTest(name = "REJECTED from {0}")
  @EnumSource(
      value = ApplicationStatus.class,
      names = {"SUBMITTED", "VIEWED", "SHORTLISTED"})
  @DisplayName(
      "T-BC13-A11 AC-BC13-09 REJECTED is reachable from every non-terminal employer stage; one #41 old to REJECTED and no #42")
  void rejectFromAnyStage(ApplicationStatus from) {
    Seeded s = h.application(from);

    assertSuccess(change(s.id(), ApplicationStatus.REJECTED, s.recruiter()));

    assertThat(h.app(s.id()).status()).isEqualTo(ApplicationStatus.REJECTED);
    assertThat(h.events.events())
        .containsExactly(
            new ApplicationStatusChanged(
                s.id().value(), from.name(), "REJECTED", s.seeker(), s.job(), s.employer()));
  }

  @ParameterizedTest(name = "{0} to {1}")
  @MethodSource("everyStatusAndTarget")
  @DisplayName(
      "T-BC13-A10 AC-BC13-09 INV-BC13-07 every (status, target) pair follows the §5.2 table exactly: an allowed move succeeds (#41, and #42 for HIRED), every other is APPLICATION_TRACKING_INVALID_TRANSITION (409 INVALID_STATE) with status, history and events unchanged; terminal statuses are final")
  void transitionTable(ApplicationStatus from, ApplicationStatus to) {
    Seeded s = h.application(from);
    int history = h.app(s.id()).statusHistory().size();

    Result<Void> r = change(s.id(), to, s.recruiter());

    if (ALLOWED.get(from).contains(to)) {
      assertSuccess(r);
      assertThat(h.app(s.id()).status()).isEqualTo(to);
      assertThat(h.app(s.id()).statusHistory()).hasSize(history + 1);
      assertThat(h.published(ApplicationStatusChanged.class)).hasSize(1);
      assertThat(h.published(CandidateHired.class)).hasSize(to == ApplicationStatus.HIRED ? 1 : 0);
    } else {
      assertFailure(r, Codes.INVALID_TRANSITION, ErrorKind.INVALID_STATE);
      assertThat(h.app(s.id()).status()).isEqualTo(from);
      assertThat(h.app(s.id()).statusHistory()).hasSize(history);
      assertThat(h.events.events()).isEmpty();
    }
  }

  @ParameterizedTest(name = "target {0}")
  @EnumSource(
      value = ApplicationStatus.class,
      names = {"SUBMITTED", "WITHDRAWN", "CLOSED"})
  @DisplayName(
      "T-BC13-U15 AC-BC13-09 a target outside VIEWED, SHORTLISTED, HIRED, REJECTED is APPLICATION_TRACKING_INVALID_TARGET_STATUS (400 VALIDATION); nothing changes")
  void invalidTarget(ApplicationStatus target) {
    Seeded s = h.application(ApplicationStatus.VIEWED);

    assertFailure(
        change(s.id(), target, s.recruiter()), Codes.INVALID_TARGET_STATUS, ErrorKind.VALIDATION);

    assertThat(h.app(s.id()).status()).isEqualTo(ApplicationStatus.VIEWED);
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC13-A10 an OWNER of the employer and a RECRUITER of it can both review the same application")
  void ownerAndRecruiterBothMayReview() {
    Seeded s = h.application(ApplicationStatus.SUBMITTED);
    Actor owner = h.owner(s.employer());

    assertSuccess(open(s.id(), owner));
    assertSuccess(change(s.id(), ApplicationStatus.SHORTLISTED, s.recruiter()));
    assertSuccess(change(s.id(), ApplicationStatus.REJECTED, owner));

    assertThat(h.app(s.id()).status()).isEqualTo(ApplicationStatus.REJECTED);
  }

  // ------------------------------------------------------------------ lists (A17)

  @Test
  @DisplayName(
      "T-BC13-A17 AC-BC13-08 AC-BC13-15 INV-BC13-13 an employer with jobs J1 and J2: list(J1) has J1's applications only, list(all) has all of the employer's and none of another employer's; a purged application is in neither; a foreign job id gives an empty page, not an error")
  void employerLists() {
    EmployerId employer = h.newEmployer();
    EmployerId other = h.newEmployer();
    JobPostingId j1 = h.employerJob(employer);
    JobPostingId j2 = h.employerJob(employer);
    JobPostingId foreign = h.employerJob(other);
    Actor recruiter = h.recruiter(employer);
    ApplicationId a1 = h.apply(h.newSeeker(), j1);
    h.clock.advance(Duration.ofMinutes(1));
    ApplicationId a2 = h.apply(h.newSeeker(), j1);
    h.clock.advance(Duration.ofMinutes(1));
    ApplicationId a3 = h.apply(h.newSeeker(), j2);
    h.apply(h.newSeeker(), foreign);
    ApplicationId purged = h.apply(h.newSeeker(), j1);
    h.purgeByFixture(purged);

    assertThat(h.employerListIds(recruiter, j1)).containsExactlyInAnyOrder(a1.value(), a2.value());
    assertThat(h.employerListIds(recruiter, null))
        .containsExactlyInAnyOrder(a1.value(), a2.value(), a3.value());
    assertThat(h.employerListIds(recruiter, foreign)).isEmpty();
    assertThat(h.employerListIds(h.owner(employer), null))
        .containsExactlyInAnyOrder(a1.value(), a2.value(), a3.value());
  }

  @Test
  @DisplayName(
      "T-BC13-A17 the employer list items carry the application, job, title, seeker id, submittedAt, status and lastStatusChangeAt; the status filter and paging (totalItems) work")
  void employerListItemsFilterAndPaging() {
    EmployerId employer = h.newEmployer();
    JobPostingId job = h.employerJob(employer);
    Actor recruiter = h.recruiter(employer);
    JobSeekerId s1 = h.newSeeker();
    var t1 = h.clock.instant();
    ApplicationId a1 = h.apply(s1, job);
    h.clock.advance(Duration.ofMinutes(1));
    ApplicationId a2 = h.apply(h.newSeeker(), job);
    h.clock.advance(Duration.ofMinutes(1));
    ApplicationId a3 = h.apply(h.newSeeker(), job);
    h.clock.advance(Duration.ofMinutes(1));
    var openedAt = h.clock.instant();
    h.open(a1, recruiter);

    Page<EmployerApplicationView> viewed =
        assertSuccess(
            h.bus.ask(
                new ListEmployerApplications(recruiter, null, ApplicationStatus.VIEWED, 0, 10)));
    Page<EmployerApplicationView> p0 =
        assertSuccess(h.bus.ask(new ListEmployerApplications(recruiter, job, null, 0, 2)));
    Page<EmployerApplicationView> p1 =
        assertSuccess(h.bus.ask(new ListEmployerApplications(recruiter, job, null, 1, 2)));

    assertThat(viewed.items()).hasSize(1);
    EmployerApplicationView item = viewed.items().get(0);
    assertThat(item.applicationId()).isEqualTo(a1.value());
    assertThat(item.jobPostingId()).isEqualTo(job.value());
    assertThat(item.jobTitle()).isEqualTo(Fixtures.JOB_TITLE);
    assertThat(item.jobSeekerId()).isEqualTo(s1.value());
    assertThat(item.submittedAt()).isEqualTo(t1);
    assertThat(item.status()).isEqualTo("VIEWED");
    assertThat(item.lastStatusChangeAt()).isEqualTo(openedAt);
    assertThat(p0.items()).hasSize(2);
    assertThat(p1.items()).hasSize(1);
    assertThat(p0.totalItems()).isEqualTo(3);
    assertThat(p1.totalItems()).isEqualTo(3);
    assertThat(p0.items())
        .extracting(EmployerApplicationView::applicationId)
        .doesNotContainAnyElementsOf(
            p1.items().stream().map(EmployerApplicationView::applicationId).toList());
    assertThat(
            java.util.stream.Stream.concat(p0.items().stream(), p1.items().stream())
                .map(EmployerApplicationView::applicationId)
                .toList())
        .containsExactlyInAnyOrder(a1.value(), a2.value(), a3.value());
  }

  @Test
  @DisplayName(
      "T-BC13-A17 an actor without any employer membership gets APPLICATION_TRACKING_NOT_EMPLOYER_MEMBER (403 FORBIDDEN) from the list")
  void nonMemberCannotList() {
    h.application(ApplicationStatus.SUBMITTED);

    assertFailure(
        h.bus.ask(new ListEmployerApplications(h.strangerEmployer(), null, null, 0, 10)),
        Codes.NOT_EMPLOYER_MEMBER,
        ErrorKind.FORBIDDEN);
  }

  // ------------------------------------------------------------------ purged applications (AC-15)

  @Test
  @DisplayName(
      "T-BC13-U17 AC-BC13-15 INV-BC13-13 a purged application is invisible to its employer: open and a status change are APPLICATION_TRACKING_NOT_FOUND (404), nothing changes, no event, and the CV link is never requested")
  void purgedApplicationIsNotFoundForTheEmployer() {
    Seeded s = h.application(ApplicationStatus.SUBMITTED);
    h.purgeByFixture(s.id());

    assertFailure(open(s.id(), s.recruiter()), Codes.NOT_FOUND, ErrorKind.NOT_FOUND);
    assertFailure(
        change(s.id(), ApplicationStatus.REJECTED, s.recruiter()),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);

    assertThat(h.app(s.id()).status()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(h.events.events()).isEmpty();
    assertThat(h.resumeLinks.calls()).isEmpty();
  }

  // ------------------------------------------------------------------ logs (NFR-39)

  @Test
  @DisplayName(
      "T-BC13-A19 NFR-39 R18 slice plan rule 9 apply, open, shortlist and hire write no log line that contains the profile body, the job title, the employer name or the signed CV URL")
  void logsCarryNoPersonalOrCredentialValues() {
    EmployerId employer = h.newEmployer();
    JobPostingId job = h.employerJob(employer);
    JobSeekerId seeker = h.newSeeker();
    DocumentId cv = h.newDocument();
    Actor recruiter = h.recruiter(employer);
    List<String> lines;
    try (LogCapture logs = new LogCapture()) {
      h.profile(seeker, cv);
      ApplicationId id = h.apply(seeker, job);
      assertSuccess(open(id, recruiter));
      h.change(id, ApplicationStatus.SHORTLISTED, recruiter);
      h.change(id, ApplicationStatus.HIRED, recruiter);
      lines = logs.texts();
    }

    assertThat(lines)
        .noneMatch(l ->
            l.contains(Fixtures.PROFILE_MARKER)
                || l.contains("confidential-title-9")
                || l.contains(Fixtures.EMPLOYER_NAME)
                || l.contains("secret-signature")
                || l.contains(Fixtures.cvUrl(cv.value().toString()).toString()));
  }
}
