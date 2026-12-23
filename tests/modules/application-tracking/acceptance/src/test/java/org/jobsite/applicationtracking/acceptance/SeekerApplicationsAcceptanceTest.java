package org.jobsite.applicationtracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.applicationtracking.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.applicationtracking.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.jobsite.applicationtracking.acceptance.support.ApplicationTrackingHarness;
import org.jobsite.applicationtracking.acceptance.support.ApplicationTrackingHarness.Seeded;
import org.jobsite.applicationtracking.acceptance.support.Codes;
import org.jobsite.applicationtracking.acceptance.support.Fixtures;
import org.jobsite.applicationtracking.application.command.WithdrawApplication;
import org.jobsite.applicationtracking.application.query.FindApplicationSummary;
import org.jobsite.applicationtracking.application.query.GetMyApplication;
import org.jobsite.applicationtracking.application.query.ListMyApplications;
import org.jobsite.applicationtracking.application.query.SeekerApplicationDetail;
import org.jobsite.applicationtracking.application.query.SeekerApplicationView;
import org.jobsite.applicationtracking.application.query.StatusChangeView;
import org.jobsite.applicationtracking.contracts.api.ApplicationSummaryView;
import org.jobsite.applicationtracking.contracts.events.ApplicationStatusChanged;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.domain.model.StatusActorType;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S2: the seeker's dashboard, withdrawal and the no-PII summary reader (US-83; AC-BC13-06,
 * 11; T-BC13-A12, A16, A18).
 */
@Tag("BC-13")
class SeekerApplicationsAcceptanceTest {

  private final ApplicationTrackingHarness h = new ApplicationTrackingHarness();

  private Result<Void> withdraw(ApplicationId id, JobSeekerId seeker) {
    return h.bus.send(new WithdrawApplication(id, h.seekerActor(seeker)));
  }

  // ------------------------------------------------------------------ withdrawal (A12, AC-11)

  @Test
  @DisplayName(
      "T-BC13-A12 AC-BC13-11 AC-BC13-07 the applicant withdraws a SUBMITTED application: WITHDRAWN, one history entry (APPLICANT, the seeker's user, now) and one ApplicationStatusChanged (#41) SUBMITTED to WITHDRAWN with seeker, job and employer set")
  void withdrawFromSubmitted() {
    Seeded s = h.application(ApplicationStatus.SUBMITTED);

    assertSuccess(withdraw(s.id(), s.seeker()));

    var a = h.app(s.id());
    assertThat(a.status()).isEqualTo(ApplicationStatus.WITHDRAWN);
    assertThat(a.statusHistory()).hasSize(2);
    var last = a.statusHistory().get(1);
    assertThat(last.sequence()).isEqualTo(2);
    assertThat(last.from()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(last.to()).isEqualTo(ApplicationStatus.WITHDRAWN);
    assertThat(last.actorType()).isEqualTo(StatusActorType.APPLICANT);
    assertThat(last.actorUserAccountId()).isEqualTo(new UserAccountId(s.seeker().value()));
    assertThat(last.at()).isEqualTo(h.clock.instant());
    assertThat(h.events.events())
        .containsExactly(
            new ApplicationStatusChanged(
                s.id().value(), "SUBMITTED", "WITHDRAWN", s.seeker(), s.job(), s.employer()));
  }

  @Test
  @DisplayName(
      "T-BC13-A12 AC-BC13-11 a VIEWED application can be withdrawn too (#41 VIEWED to WITHDRAWN)")
  void withdrawFromViewed() {
    Seeded s = h.application(ApplicationStatus.VIEWED);

    assertSuccess(withdraw(s.id(), s.seeker()));

    assertThat(h.app(s.id()).status()).isEqualTo(ApplicationStatus.WITHDRAWN);
    assertThat(h.published(ApplicationStatusChanged.class))
        .extracting(e -> e.oldStatus() + ">" + e.newStatus())
        .containsExactly("VIEWED>WITHDRAWN");
  }

  @Test
  @DisplayName(
      "T-BC13-A12 AC-BC13-11 INV-BC13-06 from SHORTLISTED and from every terminal status withdrawing is APPLICATION_TRACKING_INVALID_TRANSITION (409 INVALID_STATE): status and history unchanged, no event")
  void withdrawOnlyFromSubmittedOrViewed() {
    for (ApplicationStatus status :
        List.of(
            ApplicationStatus.SHORTLISTED,
            ApplicationStatus.HIRED,
            ApplicationStatus.REJECTED,
            ApplicationStatus.WITHDRAWN,
            ApplicationStatus.CLOSED)) {
      Seeded s = h.application(status);
      int history = h.app(s.id()).statusHistory().size();

      assertFailure(
          withdraw(s.id(), s.seeker()), Codes.INVALID_TRANSITION, ErrorKind.INVALID_STATE);

      assertThat(h.app(s.id()).status()).as(status.name()).isEqualTo(status);
      assertThat(h.app(s.id()).statusHistory()).as(status.name()).hasSize(history);
      assertThat(h.events.events()).as(status.name()).isEmpty();
    }
  }

  @Test
  @DisplayName(
      "T-BC13-A12 AC-BC13-11 only the applicant: another seeker's withdrawal and an unknown id are APPLICATION_TRACKING_NOT_FOUND (404 NOT_FOUND), the application is untouched and nothing is published")
  void foreignWithdrawalIsNotFound() {
    Seeded s = h.application(ApplicationStatus.SUBMITTED);

    assertFailure(withdraw(s.id(), h.newSeeker()), Codes.NOT_FOUND, ErrorKind.NOT_FOUND);
    assertFailure(
        withdraw(new ApplicationId(h.newJob().value()), s.seeker()),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);

    assertThat(h.app(s.id()).status()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(h.events.events()).isEmpty();
  }

  // ------------------------------------------------------------------ dashboard (A16, AC-06)

  @Test
  @DisplayName(
      "T-BC13-A16 AC-BC13-06 ListMyApplications: the seeker's 3 applications in 2 statuses come with job title, title language, employer name, submittedAt, status and lastStatusChangeAt, newest first (slice plan S2); nobody else's application is in the list")
  void dashboardListsOwnApplications() {
    EmployerId employer = h.newEmployer();
    JobPostingId j1 = h.employerJob(h.newJob(), employer, "First job");
    JobPostingId j2 = h.employerJob(h.newJob(), employer, "Second job");
    JobPostingId j3 = h.employerJob(h.newJob(), employer, "Third job");
    var recruiter = h.recruiter(employer);
    JobSeekerId seeker = h.newSeeker();
    var t1 = h.clock.instant();
    ApplicationId a1 = h.apply(seeker, j1);
    h.clock.advance(Duration.ofMinutes(1));
    var t2 = h.clock.instant();
    ApplicationId a2 = h.apply(seeker, j2);
    h.clock.advance(Duration.ofMinutes(1));
    var t3 = h.clock.instant();
    ApplicationId a3 = h.apply(seeker, j3);
    h.clock.advance(Duration.ofMinutes(1));
    var openedAt = h.clock.instant();
    h.open(a2, recruiter);
    h.apply(h.newSeeker(), j1);

    List<SeekerApplicationView> items = h.myApplications(seeker);

    assertThat(items)
        .extracting(SeekerApplicationView::applicationId)
        .containsExactly(a3.value(), a2.value(), a1.value());
    assertThat(items)
        .extracting(SeekerApplicationView::status)
        .containsExactly("SUBMITTED", "VIEWED", "SUBMITTED");
    assertThat(items)
        .extracting(SeekerApplicationView::jobTitle)
        .containsExactly("Third job", "Second job", "First job");
    assertThat(items)
        .extracting(SeekerApplicationView::jobPostingId)
        .containsExactly(j3.value(), j2.value(), j1.value());
    assertThat(items)
        .extracting(SeekerApplicationView::employerName)
        .containsOnly(Fixtures.EMPLOYER_NAME);
    assertThat(items).extracting(SeekerApplicationView::jobTitleLanguage).containsOnly("EN");
    assertThat(items).extracting(SeekerApplicationView::submittedAt).containsExactly(t3, t2, t1);
    assertThat(items)
        .extracting(SeekerApplicationView::lastStatusChangeAt)
        .containsExactly(t3, openedAt, t1);
  }

  @Test
  @DisplayName(
      "T-BC13-A16 ListMyApplications pages with the kernel Page: size 2 gives 2 + 1 items and totalItems 3")
  void dashboardPages() {
    EmployerId employer = h.newEmployer();
    JobSeekerId seeker = h.newSeeker();
    for (int i = 0; i < 3; i++) {
      h.apply(seeker, h.employerJob(employer));
      h.clock.advance(Duration.ofMinutes(1));
    }

    Page<SeekerApplicationView> p0 =
        assertSuccess(h.bus.ask(new ListMyApplications(h.seekerActor(seeker), 0, 2)));
    Page<SeekerApplicationView> p1 =
        assertSuccess(h.bus.ask(new ListMyApplications(h.seekerActor(seeker), 1, 2)));

    assertThat(p0.items()).hasSize(2);
    assertThat(p1.items()).hasSize(1);
    assertThat(p0.totalItems()).isEqualTo(3);
    assertThat(p1.totalItems()).isEqualTo(3);
    assertThat(p0.items()).doesNotContainAnyElementsOf(p1.items());
  }

  @Test
  @DisplayName(
      "T-BC13-A16 AC-BC13-06 GetMyApplication returns the view and the full status history in order (submission, employer open), with from, to, actor type, time and closure reason, and no user ids")
  void detailShowsTheHistory() {
    Seeded s = h.application(ApplicationStatus.SUBMITTED);
    h.open(s.id(), s.recruiter());
    var openedAt = h.clock.instant();

    SeekerApplicationDetail detail =
        assertSuccess(h.bus.ask(new GetMyApplication(s.id(), h.seekerActor(s.seeker()))));

    assertThat(detail.view().applicationId()).isEqualTo(s.id().value());
    assertThat(detail.view().status()).isEqualTo("VIEWED");
    assertThat(detail.view().jobTitle()).isEqualTo(Fixtures.JOB_TITLE);
    assertThat(detail.history())
        .extracting(StatusChangeView::from, StatusChangeView::to, StatusChangeView::actorType)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(null, "SUBMITTED", "APPLICANT"),
            org.assertj.core.groups.Tuple.tuple("SUBMITTED", "VIEWED", "EMPLOYER_MEMBER"));
    assertThat(detail.history().get(1).at()).isEqualTo(openedAt);
    assertThat(detail.history()).extracting(StatusChangeView::closureReason).containsOnlyNulls();
    assertThat(Arrays.stream(StatusChangeView.class.getRecordComponents()).map(c -> c.getName()))
        .containsExactly("from", "to", "actorType", "at", "closureReason");
  }

  @Test
  @DisplayName(
      "T-BC13-A16 another seeker's application and an unknown id are APPLICATION_TRACKING_NOT_FOUND (404) for GetMyApplication")
  void detailOfForeignApplicationIsNotFound() {
    Seeded s = h.application(ApplicationStatus.SUBMITTED);

    assertFailure(
        h.bus.ask(new GetMyApplication(s.id(), h.seekerActor(h.newSeeker()))),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.ask(
            new GetMyApplication(new ApplicationId(h.newJob().value()), h.seekerActor(s.seeker()))),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }

  // ------------------------------------------------------------------ summary reader (A18)

  @Test
  @DisplayName(
      "T-BC13-A18 AC-BC13-07 FindApplicationSummary (the ApplicationReader query): the summary has the ids, the status, submittedAt and lastStatusChangeAt (= submittedAt when nothing changed, the change time after one); an unknown id is a Success with an empty Optional")
  void summaryReader() {
    Seeded s = h.application(ApplicationStatus.SUBMITTED);
    var submittedAt = h.app(s.id()).submittedAt();

    Optional<ApplicationSummaryView> before =
        assertSuccess(h.bus.ask(new FindApplicationSummary(s.id().value())));
    h.open(s.id(), s.recruiter());
    var openedAt = h.clock.instant();
    Optional<ApplicationSummaryView> after =
        assertSuccess(h.bus.ask(new FindApplicationSummary(s.id().value())));

    assertThat(before)
        .contains(
            new ApplicationSummaryView(
                s.id().value(),
                s.seeker(),
                s.job(),
                s.employer(),
                "SUBMITTED",
                submittedAt,
                submittedAt));
    assertThat(after)
        .contains(
            new ApplicationSummaryView(
                s.id().value(),
                s.seeker(),
                s.job(),
                s.employer(),
                "VIEWED",
                submittedAt,
                openedAt));
    assertThat(assertSuccess(h.bus.ask(new FindApplicationSummary(h.newJob().value())))).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC13-A18 G-XQ-17 the summary of a purged application has a null jobSeekerId and keeps job, employer and status; the record has no name, email or mobile component")
  void summaryOfPurgedApplicationHasNoSeeker() {
    Seeded s = h.application(ApplicationStatus.VIEWED);
    h.purgeByFixture(s.id());

    ApplicationSummaryView view =
        assertSuccess(h.bus.ask(new FindApplicationSummary(s.id().value()))).orElseThrow();

    assertThat(view.jobSeekerId()).isNull();
    assertThat(view.jobPostingId()).isEqualTo(s.job());
    assertThat(view.employerId()).isEqualTo(s.employer());
    assertThat(view.status()).isEqualTo("VIEWED");
    assertThat(
            Arrays.stream(ApplicationSummaryView.class.getRecordComponents())
                .map(c -> c.getName().toLowerCase()))
        .noneMatch(n -> Fixtures.PERSONAL_DATA_WORDS.stream().anyMatch(n::contains));
  }
}
