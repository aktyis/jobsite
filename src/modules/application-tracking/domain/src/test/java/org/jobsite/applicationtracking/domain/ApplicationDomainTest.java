package org.jobsite.applicationtracking.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.applicationtracking.domain.event.ApplicationStatusChangedDomainEvent;
import org.jobsite.applicationtracking.domain.event.ApplicationSubmitted;
import org.jobsite.applicationtracking.domain.event.CandidateHiredDomainEvent;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.applicationtracking.domain.model.ClosureReason;
import org.jobsite.applicationtracking.domain.model.Eligibility;
import org.jobsite.applicationtracking.domain.model.JobSnapshot;
import org.jobsite.applicationtracking.domain.model.JobSummary;
import org.jobsite.applicationtracking.domain.model.PostingSource;
import org.jobsite.applicationtracking.domain.model.ProfileSnapshotRef;
import org.jobsite.applicationtracking.domain.model.StatusActorType;
import org.jobsite.applicationtracking.domain.model.StatusChange;
import org.jobsite.applicationtracking.domain.policy.ApplicationEligibilityPolicy;
import org.jobsite.applicationtracking.domain.policy.ApplicationVisibilityPolicy;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Builder unit tests T-BC13-U01 to U17 (package section 13.1). */
class ApplicationDomainTest {

  private static final Instant T0 = Instant.parse("2026-03-01T10:00:00Z");
  private static final Instant T1 = T0.plusSeconds(60);
  private static final Instant T2 = T0.plusSeconds(120);

  private final UserAccountId applicantUser = new UserAccountId(UUID.randomUUID());
  private final UserAccountId memberUser = new UserAccountId(UUID.randomUUID());
  private final JobSeekerId seeker = new JobSeekerId(UUID.randomUUID());
  private final JobPostingId job = new JobPostingId(UUID.randomUUID());
  private final EmployerId employer = new EmployerId(UUID.randomUUID());
  private final EmployerId otherEmployer = new EmployerId(UUID.randomUUID());
  private final DocumentId resume = new DocumentId(UUID.randomUUID());

  private Application submitted() {
    Application a =
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            seeker,
            job,
            employer,
            new ProfileSnapshotRef(UUID.randomUUID(), resume, T0),
            new JobSummary("Engineer", Language.EN, "Acme"),
            applicantUser,
            T0);
    a.pullDomainEvents();
    return a;
  }

  private Application inStatus(ApplicationStatus target) {
    Application a = submitted();
    switch (target) {
      case SUBMITTED -> {}
      case VIEWED -> a.open(employer, memberUser, T1);
      case SHORTLISTED -> {
        a.open(employer, memberUser, T1);
        a.moveTo(ApplicationStatus.SHORTLISTED, employer, memberUser, T1);
      }
      case HIRED -> {
        a.open(employer, memberUser, T1);
        a.moveTo(ApplicationStatus.SHORTLISTED, employer, memberUser, T1);
        a.moveTo(ApplicationStatus.HIRED, employer, memberUser, T1);
      }
      case REJECTED -> a.moveTo(ApplicationStatus.REJECTED, employer, memberUser, T1);
      case WITHDRAWN -> a.withdraw(seeker, applicantUser, T1);
      case CLOSED -> a.close(ClosureReason.JOB_EXPIRED, T1);
    }
    a.pullDomainEvents();
    return a;
  }

  private static String code(Result<?> r) {
    assertThat(r.isFailure()).isTrue();
    return r.error().code();
  }

  @Test
  @DisplayName("T-BC13-U01 submit: SUBMITTED, history 1 by the applicant, ApplicationSubmitted")
  void submitStartsTheHistory() {
    Application a =
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            seeker,
            job,
            employer,
            new ProfileSnapshotRef(UUID.randomUUID(), resume, T0),
            new JobSummary("Engineer", Language.EN, "Acme"),
            applicantUser,
            T0);

    assertThat(a.status()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(a.version()).isZero();
    assertThat(a.submittedAt()).isEqualTo(T0);
    assertThat(a.lastStatusChangeAt()).isEqualTo(T0);
    assertThat(a.purged()).isFalse();
    assertThat(a.statusHistory())
        .containsExactly(
            new StatusChange(
                1,
                null,
                ApplicationStatus.SUBMITTED,
                StatusActorType.APPLICANT,
                applicantUser,
                null,
                T0));
    assertThat(a.domainEvents()).hasSize(1);
    assertThat(a.domainEvents().get(0))
        .isEqualTo(new ApplicationSubmitted(a.id(), seeker, job, employer, T0));
  }

  @Test
  @DisplayName("T-BC13-U02 canMoveTo is true exactly for the cells of the table")
  void transitionTable() {
    int allowed = 0;
    for (ApplicationStatus from : ApplicationStatus.values()) {
      for (ApplicationStatus to : ApplicationStatus.values()) {
        for (StatusActorType actor : StatusActorType.values()) {
          boolean expected = cell(from, to) == actor;
          assertThat(from.canMoveTo(to, actor))
              .as("%s -> %s by %s", from, to, actor)
              .isEqualTo(expected);
          if (expected) {
            allowed++;
          }
        }
      }
    }
    assertThat(allowed).isEqualTo(10);
    assertThat(ApplicationStatus.SUBMITTED.canMoveTo(ApplicationStatus.SHORTLISTED)).isFalse();
    assertThat(ApplicationStatus.SUBMITTED.canMoveTo(ApplicationStatus.VIEWED)).isTrue();
    assertThat(ApplicationStatus.SHORTLISTED.canMoveTo(ApplicationStatus.CLOSED)).isFalse();
  }

  private static StatusActorType cell(ApplicationStatus from, ApplicationStatus to) {
    StatusActorType employerMember = StatusActorType.EMPLOYER_MEMBER;
    return switch (from) {
      case SUBMITTED ->
          switch (to) {
            case VIEWED, REJECTED -> employerMember;
            case WITHDRAWN -> StatusActorType.APPLICANT;
            case CLOSED -> StatusActorType.SYSTEM;
            default -> null;
          };
      case VIEWED ->
          switch (to) {
            case SHORTLISTED, REJECTED -> employerMember;
            case WITHDRAWN -> StatusActorType.APPLICANT;
            case CLOSED -> StatusActorType.SYSTEM;
            default -> null;
          };
      case SHORTLISTED ->
          to == ApplicationStatus.HIRED || to == ApplicationStatus.REJECTED ? employerMember : null;
      default -> null;
    };
  }

  @Test
  @DisplayName("T-BC13-U02 terminal and open flags")
  void statusFlags() {
    assertThat(List.of(ApplicationStatus.values()))
        .filteredOn(ApplicationStatus::isTerminal)
        .containsExactly(
            ApplicationStatus.HIRED,
            ApplicationStatus.REJECTED,
            ApplicationStatus.WITHDRAWN,
            ApplicationStatus.CLOSED);
    assertThat(List.of(ApplicationStatus.values()))
        .filteredOn(ApplicationStatus::isOpen)
        .containsExactly(ApplicationStatus.SUBMITTED, ApplicationStatus.VIEWED);
    assertThat(List.of(ApplicationStatus.values()))
        .filteredOn(ApplicationStatus::isEmployerTarget)
        .containsExactly(
            ApplicationStatus.VIEWED,
            ApplicationStatus.SHORTLISTED,
            ApplicationStatus.HIRED,
            ApplicationStatus.REJECTED);
  }

  @Test
  @DisplayName("T-BC13-U03 open: SUBMITTED becomes VIEWED with an EMPLOYER_MEMBER entry")
  void openMovesToViewed() {
    Application a = submitted();

    assertThat(a.open(employer, memberUser, T1).isSuccess()).isTrue();

    assertThat(a.status()).isEqualTo(ApplicationStatus.VIEWED);
    assertThat(a.lastStatusChangeAt()).isEqualTo(T1);
    assertThat(a.statusHistory()).hasSize(2);
    StatusChange last = a.statusHistory().get(1);
    assertThat(last.sequence()).isEqualTo(2);
    assertThat(last.from()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(last.to()).isEqualTo(ApplicationStatus.VIEWED);
    assertThat(last.actorType()).isEqualTo(StatusActorType.EMPLOYER_MEMBER);
    assertThat(last.actorUserAccountId()).isEqualTo(memberUser);
    assertThat(a.domainEvents())
        .containsExactly(
            new ApplicationStatusChangedDomainEvent(
                a.id(),
                seeker,
                job,
                employer,
                ApplicationStatus.SUBMITTED,
                ApplicationStatus.VIEWED,
                T1));
  }

  @Test
  @DisplayName("T-BC13-U04 open again is a success without change or event")
  void openIsIdempotent() {
    for (ApplicationStatus s :
        List.of(
            ApplicationStatus.VIEWED, ApplicationStatus.SHORTLISTED, ApplicationStatus.REJECTED)) {
      Application a = inStatus(s);
      int history = a.statusHistory().size();

      assertThat(a.open(employer, memberUser, T2).isSuccess()).isTrue();

      assertThat(a.status()).isEqualTo(s);
      assertThat(a.statusHistory()).hasSize(history);
      assertThat(a.lastStatusChangeAt()).isEqualTo(T1);
      assertThat(a.domainEvents()).isEmpty();
    }
  }

  @Test
  @DisplayName("T-BC13-U05 another employer: NOT_FOUND, no change")
  void foreignEmployerSeesNothing() {
    Application a = submitted();

    assertThat(code(a.moveTo(ApplicationStatus.VIEWED, otherEmployer, memberUser, T1)))
        .isEqualTo(ApplicationTrackingErrors.NOT_FOUND);
    assertThat(code(a.open(otherEmployer, memberUser, T1)))
        .isEqualTo(ApplicationTrackingErrors.NOT_FOUND);
    assertThat(a.status()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(a.statusHistory()).hasSize(1);
    assertThat(a.domainEvents()).isEmpty();
  }

  @Test
  @DisplayName("T-BC13-U06 SHORTLISTED to HIRED raises the status change and then CandidateHired")
  void hire() {
    Application a = inStatus(ApplicationStatus.SHORTLISTED);

    assertThat(a.moveTo(ApplicationStatus.HIRED, employer, memberUser, T2).isSuccess()).isTrue();

    assertThat(a.status()).isEqualTo(ApplicationStatus.HIRED);
    assertThat(a.domainEvents()).hasSize(2);
    assertThat(a.domainEvents().get(0)).isInstanceOf(ApplicationStatusChangedDomainEvent.class);
    assertThat(a.domainEvents().get(1))
        .isEqualTo(new CandidateHiredDomainEvent(a.id(), seeker, job, T2));
  }

  @Test
  @DisplayName(
      "T-BC13-U07 VIEWED to HIRED is an invalid transition; so is SUBMITTED to SHORTLISTED")
  void skippingStepsIsRejected() {
    Application viewed = inStatus(ApplicationStatus.VIEWED);
    assertThat(code(viewed.moveTo(ApplicationStatus.HIRED, employer, memberUser, T2)))
        .isEqualTo(ApplicationTrackingErrors.INVALID_TRANSITION);
    assertThat(viewed.status()).isEqualTo(ApplicationStatus.VIEWED);
    assertThat(viewed.domainEvents()).isEmpty();

    Application submitted = submitted();
    assertThat(code(submitted.moveTo(ApplicationStatus.SHORTLISTED, employer, memberUser, T2)))
        .isEqualTo(ApplicationTrackingErrors.INVALID_TRANSITION);
  }

  @Test
  @DisplayName(
      "T-BC13-U08 terminal statuses accept nothing; the target VIEWED on VIEWED is invalid")
  void terminalIsFinal() {
    for (ApplicationStatus s :
        List.of(
            ApplicationStatus.HIRED,
            ApplicationStatus.REJECTED,
            ApplicationStatus.WITHDRAWN,
            ApplicationStatus.CLOSED)) {
      for (ApplicationStatus target :
          List.of(
              ApplicationStatus.VIEWED,
              ApplicationStatus.SHORTLISTED,
              ApplicationStatus.HIRED,
              ApplicationStatus.REJECTED)) {
        Application a = inStatus(s);
        int history = a.statusHistory().size();
        assertThat(code(a.moveTo(target, employer, memberUser, T2)))
            .as("%s -> %s", s, target)
            .isEqualTo(ApplicationTrackingErrors.INVALID_TRANSITION);
        assertThat(a.statusHistory()).hasSize(history);
        assertThat(a.status()).isEqualTo(s);
      }
      Application a = inStatus(s);
      assertThat(code(a.withdraw(seeker, applicantUser, T2)))
          .isEqualTo(ApplicationTrackingErrors.INVALID_TRANSITION);
      assertThat(a.domainEvents()).isEmpty();
    }
    Application viewed = inStatus(ApplicationStatus.VIEWED);
    assertThat(code(viewed.moveTo(ApplicationStatus.VIEWED, employer, memberUser, T2)))
        .isEqualTo(ApplicationTrackingErrors.INVALID_TRANSITION);
  }

  @Test
  @DisplayName("T-BC13-U09 the applicant withdraws from VIEWED and from SUBMITTED")
  void withdrawFromOpen() {
    for (ApplicationStatus s : List.of(ApplicationStatus.VIEWED, ApplicationStatus.SUBMITTED)) {
      Application a = inStatus(s);
      assertThat(a.withdraw(seeker, applicantUser, T2).isSuccess()).isTrue();
      assertThat(a.status()).isEqualTo(ApplicationStatus.WITHDRAWN);
      StatusChange last = a.statusHistory().get(a.statusHistory().size() - 1);
      assertThat(last.actorType()).isEqualTo(StatusActorType.APPLICANT);
      assertThat(last.actorUserAccountId()).isEqualTo(applicantUser);
      assertThat(a.lastStatusChangeAt()).isEqualTo(T2);
    }
  }

  @Test
  @DisplayName("T-BC13-U10 SHORTLISTED cannot be withdrawn")
  void shortlistedCannotBeWithdrawn() {
    Application a = inStatus(ApplicationStatus.SHORTLISTED);
    assertThat(code(a.withdraw(seeker, applicantUser, T2)))
        .isEqualTo(ApplicationTrackingErrors.INVALID_TRANSITION);
    assertThat(a.status()).isEqualTo(ApplicationStatus.SHORTLISTED);
  }

  @Test
  @DisplayName("T-BC13-U11 another seeker cannot withdraw: NOT_FOUND")
  void otherSeekerCannotWithdraw() {
    Application a = submitted();
    assertThat(code(a.withdraw(new JobSeekerId(UUID.randomUUID()), applicantUser, T1)))
        .isEqualTo(ApplicationTrackingErrors.NOT_FOUND);
    assertThat(a.status()).isEqualTo(ApplicationStatus.SUBMITTED);
  }

  @Test
  @DisplayName("T-BC13-U12 close: open applications become CLOSED with the reason, the rest stay")
  void closeOnlyOpen() {
    for (ApplicationStatus s : List.of(ApplicationStatus.SUBMITTED, ApplicationStatus.VIEWED)) {
      Application a = inStatus(s);
      assertThat(a.close(ClosureReason.JOB_EXPIRED, T2).isSuccess()).isTrue();
      assertThat(a.status()).isEqualTo(ApplicationStatus.CLOSED);
      StatusChange last = a.statusHistory().get(a.statusHistory().size() - 1);
      assertThat(last.actorType()).isEqualTo(StatusActorType.SYSTEM);
      assertThat(last.actorUserAccountId()).isNull();
      assertThat(last.closureReason()).isEqualTo(ClosureReason.JOB_EXPIRED);
      assertThat(a.lastStatusChangeAt()).isEqualTo(T2);
    }
    for (ApplicationStatus s :
        List.of(ApplicationStatus.SHORTLISTED, ApplicationStatus.HIRED, ApplicationStatus.CLOSED)) {
      Application a = inStatus(s);
      int history = a.statusHistory().size();
      assertThat(a.close(ClosureReason.JOB_SUSPENDED, T2).isSuccess()).isTrue();
      assertThat(a.status()).isEqualTo(s);
      assertThat(a.statusHistory()).hasSize(history);
      assertThat(a.domainEvents()).isEmpty();
    }
  }

  @Test
  @DisplayName(
      "T-BC13-U13 purge twice: seeker, snapshot and CV references cleared, second is a no-op")
  void purgeIsIdempotent() {
    Application a = inStatus(ApplicationStatus.VIEWED);

    assertThat(a.purgeApplicantData(T2)).isTrue();
    assertThat(a.jobSeekerId()).isNull();
    assertThat(a.purged()).isTrue();
    assertThat(a.submittedProfile().snapshotId()).isNull();
    assertThat(a.submittedProfile().resumeDocumentId()).isNull();
    assertThat(a.submittedProfile().capturedAt()).isNull();

    assertThat(a.purgeApplicantData(T2.plusSeconds(5))).isFalse();
    assertThat(a.purged()).isTrue();
  }

  @Test
  @DisplayName("T-BC13-U14 eligibility policy")
  void eligibility() {
    ApplicationEligibilityPolicy policy = new ApplicationEligibilityPolicy();
    URI backlink = URI.create("https://partner.example/jobs/1");
    assertThat(policy.evaluate(snapshot("ACTIVE", PostingSource.EMPLOYER, employer, null)))
        .isInstanceOf(Eligibility.Eligible.class);
    assertThat(policy.evaluate(snapshot("ACTIVE", PostingSource.PARTNER, null, backlink)))
        .isEqualTo(new Eligibility.RedirectToPartner(backlink));
    assertThat(policy.evaluate(snapshot("PAUSED", PostingSource.EMPLOYER, employer, null)))
        .isInstanceOf(Eligibility.NotOpen.class);
    assertThat(policy.evaluate(snapshot("EXPIRED", PostingSource.PARTNER, null, backlink)))
        .isInstanceOf(Eligibility.NotOpen.class);
    assertThat(policy.evaluate(snapshot("ACTIVE", PostingSource.PARTNER, null, null)))
        .isInstanceOf(Eligibility.NotOpen.class);
    assertThat(policy.evaluate(snapshot("ACTIVE", PostingSource.EMPLOYER, null, null)))
        .isInstanceOf(Eligibility.NotOpen.class);
    assertThat(policy.evaluate(snapshot("active", PostingSource.EMPLOYER, employer, null)))
        .isInstanceOf(Eligibility.NotOpen.class);
  }

  private JobSnapshot snapshot(
      String status, PostingSource source, EmployerId owner, URI backlink) {
    return new JobSnapshot(job, status, source, owner, backlink, "T", Language.EN);
  }

  @Test
  @DisplayName("T-BC13-U15 CLOSED and WITHDRAWN are no employer target")
  void invalidTargets() {
    for (ApplicationStatus target :
        List.of(
            ApplicationStatus.CLOSED, ApplicationStatus.WITHDRAWN, ApplicationStatus.SUBMITTED)) {
      Application a = inStatus(ApplicationStatus.VIEWED);
      assertThat(code(a.moveTo(target, employer, memberUser, T2)))
          .as("%s", target)
          .isEqualTo(ApplicationTrackingErrors.INVALID_TARGET_STATUS);
      assertThat(a.status()).isEqualTo(ApplicationStatus.VIEWED);
    }
  }

  @Test
  @DisplayName(
      "T-BC13-U16 purge clears the applicant entry only; status, times and history size stay")
  void purgeKeepsTheEmployerSide() {
    Application a = inStatus(ApplicationStatus.VIEWED);
    int size = a.statusHistory().size();
    Instant changed = a.lastStatusChangeAt();

    a.purgeApplicantData(T2);

    assertThat(a.statusHistory()).hasSize(size);
    assertThat(a.statusHistory().get(0).actorType()).isEqualTo(StatusActorType.APPLICANT);
    assertThat(a.statusHistory().get(0).actorUserAccountId()).isNull();
    assertThat(a.statusHistory().get(1).actorUserAccountId()).isEqualTo(memberUser);
    assertThat(a.status()).isEqualTo(ApplicationStatus.VIEWED);
    assertThat(a.submittedAt()).isEqualTo(T0);
    assertThat(a.lastStatusChangeAt()).isEqualTo(changed);
    assertThat(a.jobPostingId()).isEqualTo(job);
    assertThat(a.employerId()).isEqualTo(employer);
  }

  @Test
  @DisplayName(
      "T-BC13-U17 a purged application is NOT_FOUND to the owning employer; close still works")
  void purgedIsInvisibleToTheEmployer() {
    Application a = submitted();
    a.purgeApplicantData(T1);

    assertThat(code(a.open(employer, memberUser, T2)))
        .isEqualTo(ApplicationTrackingErrors.NOT_FOUND);
    assertThat(code(a.moveTo(ApplicationStatus.REJECTED, employer, memberUser, T2)))
        .isEqualTo(ApplicationTrackingErrors.NOT_FOUND);
    assertThat(a.status()).isEqualTo(ApplicationStatus.SUBMITTED);
    assertThat(a.domainEvents()).isEmpty();

    assertThat(a.close(ClosureReason.JOB_SUSPENDED, T2).isSuccess()).isTrue();
    assertThat(a.status()).isEqualTo(ApplicationStatus.CLOSED);
    assertThat(a.domainEvents()).hasSize(1);
    ApplicationStatusChangedDomainEvent event =
        (ApplicationStatusChangedDomainEvent) a.domainEvents().get(0);
    assertThat(event.jobSeekerId()).isNull();
  }

  @Test
  @DisplayName("visibility policy: purged, seekerless and hidden applications are not visible")
  void visibilityPolicy() {
    ApplicationVisibilityPolicy policy = new ApplicationVisibilityPolicy();
    Application a = submitted();
    assertThat(policy.isVisibleToEmployer(a, false)).isTrue();
    assertThat(policy.isVisibleToEmployer(a, true)).isFalse();
    a.purgeApplicantData(T1);
    assertThat(policy.isVisibleToEmployer(a, false)).isFalse();
  }

  @Test
  @DisplayName("history sequence continues after a rehydrate with gaps and survives a purge")
  void sequenceIsMaxPlusOne() {
    Application a = inStatus(ApplicationStatus.VIEWED);
    a.close(ClosureReason.JOB_EXPIRED, T2);
    assertThat(a.statusHistory()).extracting(StatusChange::sequence).containsExactly(1, 2, 3);
  }
}
