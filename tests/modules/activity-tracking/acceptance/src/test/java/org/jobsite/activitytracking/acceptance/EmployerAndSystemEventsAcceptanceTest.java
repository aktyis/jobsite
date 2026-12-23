package org.jobsite.activitytracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.jobsite.activitytracking.acceptance.support.RecordAssertions.assertRecord;
import static org.jobsite.activitytracking.acceptance.support.ResultAssertions.assertSuccess;

import java.time.LocalDate;
import java.util.List;
import org.jobsite.activitytracking.acceptance.support.ActivityTrackingHarness;
import org.jobsite.activitytracking.acceptance.support.EverySourceEvent;
import org.jobsite.activitytracking.acceptance.support.LogCapture;
import org.jobsite.activitytracking.contracts.events.BehaviorSignalRecorded;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.TargetType;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.events.EmployerRegistered;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.matching.contracts.events.CandidateAddedToTalentPool;
import org.jobsite.matching.contracts.events.CandidateSearchPerformed;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.matching.contracts.events.ShortlistGenerated;
import org.jobsite.partnerintegration.contracts.events.PartnerOnboarded;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S4 — matching, employer and system events: #14, #15, #17, #52 (BC-11, not built), #19
 * (BC-05), #22 (BC-07), #34 (BC-08), #43 and #45 (BC-01). Records, the ADDED_TO_POOL signal, SYSTEM
 * actors, and the data-minimisation rules (#34 name, #52 searchedBy).
 */
@Tag("BC-10")
class EmployerAndSystemEventsAcceptanceTest {

  private static final String ORGANIZATION = "Acme Organisation Ltd";

  private final ActivityTrackingHarness h = new ActivityTrackingHarness();

  /** Everything a record exposes through its accessors, as one string (no reliance on toString). */
  private static String visibleText(ActivityRecord r) {
    StringBuilder b = new StringBuilder();
    b.append(r.actorType()).append(' ').append(r.actorId()).append(' ');
    b.append(r.guestSessionId()).append(' ').append(r.subjectSeekerId()).append(' ');
    b.append(r.activityType()).append(' ').append(r.sourceEventId()).append(' ');
    if (r.target() != null) {
      b.append(r.target().type()).append(' ').append(r.target().id()).append(' ');
    }
    r.details().forEach((k, v) -> b.append(k).append('=').append(v).append(' '));
    return b.toString();
  }

  private final JobSeekerId s = h.newSeeker();
  private final EmployerId e = h.newEmployer();
  private final JobPostingId j = h.newJob();

  // ------------------------------------------------------------------ employer events

  @Test
  @DisplayName(
      "AC-BC10-02 #19 EmployerRegistered(E): EMPLOYER_REGISTERED, actor EMPLOYER E, no target, no subject, no #37")
  void employerRegistered() {
    assertSuccess(h.deliver(new EmployerRegistered(e, h.clock.instant())));

    assertRecord(
        h.only(ActivityType.EMPLOYER_REGISTERED),
        ActivityType.EMPLOYER_REGISTERED,
        ActivityActorType.EMPLOYER,
        e.value(),
        null,
        null,
        null);
    assertThat(h.signals()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC10-02 #22 JobPublished by employer E: JOB_PUBLISHED (business), actor EMPLOYER E, target JOB_POSTING J; a republish (new eventId) records a second row (Q-GAP-04)")
  void jobPublishedByEmployer() {
    LocalDate deadline = LocalDate.parse("2027-12-31");

    assertSuccess(
        h.deliver(new JobPublished(j, e, PostingSourceType.EMPLOYER, h.clock.instant(), deadline)));
    assertSuccess(
        h.deliver(new JobPublished(j, e, PostingSourceType.EMPLOYER, h.clock.instant(), deadline)));

    List<ActivityRecord> rows = h.records.ofType(ActivityType.JOB_PUBLISHED);
    assertThat(rows).hasSize(2);
    for (ActivityRecord r : rows) {
      assertRecord(
          r,
          ActivityType.JOB_PUBLISHED,
          ActivityActorType.EMPLOYER,
          e.value(),
          TargetType.JOB_POSTING,
          j.value().toString(),
          null);
      assertThat(r.activityType().business()).isTrue();
    }
  }

  @Test
  @DisplayName(
      "T-BC10-U20 AC-BC10-15 #22 JobPublished of a partner job (employerId = null, postingSource PARTNER): actor SYSTEM with no actorId, target JOB_POSTING J")
  void jobPublishedFromPartner() {
    assertSuccess(
        h.deliver(
            new JobPublished(
                j,
                null,
                PostingSourceType.PARTNER,
                h.clock.instant(),
                LocalDate.parse("2027-12-31"))));

    assertRecord(
        h.only(ActivityType.JOB_PUBLISHED),
        ActivityType.JOB_PUBLISHED,
        ActivityActorType.SYSTEM,
        null,
        TargetType.JOB_POSTING,
        j.value().toString(),
        null);
  }

  @Test
  @DisplayName(
      "AC-BC10-02 #15 ShortlistGenerated(X, J, E, 4): SHORTLIST_GENERATED, actor EMPLOYER E, target JOB_POSTING J, no subject, no #37")
  void shortlistGenerated() {
    assertSuccess(h.deliver(new ShortlistGenerated(h.newId(), j, e, 4)));

    assertRecord(
        h.only(ActivityType.SHORTLIST_GENERATED),
        ActivityType.SHORTLIST_GENERATED,
        ActivityActorType.EMPLOYER,
        e.value(),
        TargetType.JOB_POSTING,
        j.value().toString(),
        null);
    assertThat(h.signals()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-U04 AC-BC10-02 AC-BC10-04 #17 CandidateAddedToTalentPool(X, E, S) with consent: CANDIDATE_ADDED_TO_TALENT_POOL, actor EMPLOYER E, target JOB_SEEKER S, subject S; #37 ADDED_TO_POOL for S without a posting, weight 4.0. Without consent: the record, no #37")
  void addedToTalentPool() {
    JobSeekerId other = h.newSeeker();
    h.consent(s, true);

    assertSuccess(h.deliver(new CandidateAddedToTalentPool(h.newId(), e, s)));
    assertSuccess(h.deliver(new CandidateAddedToTalentPool(h.newId(), e, other)));

    assertThat(h.records.ofType(ActivityType.CANDIDATE_ADDED_TO_TALENT_POOL)).hasSize(2);
    ActivityRecord r =
        h.records.ofType(ActivityType.CANDIDATE_ADDED_TO_TALENT_POOL).stream()
            .filter(x -> s.value().equals(x.subjectSeekerId()))
            .findFirst()
            .orElseThrow();
    assertRecord(
        r,
        ActivityType.CANDIDATE_ADDED_TO_TALENT_POOL,
        ActivityActorType.EMPLOYER,
        e.value(),
        TargetType.JOB_SEEKER,
        s.value().toString(),
        s.value());
    assertThat(h.signals())
        .extracting(
            BehaviorSignalRecorded::jobSeekerId,
            BehaviorSignalRecorded::signalType,
            BehaviorSignalRecorded::jobPostingId,
            BehaviorSignalRecorded::weight)
        .containsExactly(tuple(s, "ADDED_TO_POOL", null, 4.0));
  }

  @Test
  @DisplayName(
      "T-BC10-A12 AC-BC10-11 INV-BC10-12 #52 CandidateSearchPerformed(E, U, J, [S1, S2], 12): CANDIDATE_SEARCHED, actor EMPLOYER E, target JOB_POSTING J, no subject, details resultCount = 12 and skillCodes = S1,S2; searchedBy is stored nowhere; no #37. With jobPostingId = null: no target")
  void candidateSearchPerformed() {
    UserAccountId recruiter = h.newAccount();
    EmployerId e2 = h.newEmployer();

    assertSuccess(
        h.deliver(new CandidateSearchPerformed(e, recruiter, j, List.of("S1", "S2"), 12)));
    assertSuccess(h.deliver(new CandidateSearchPerformed(e2, recruiter, null, List.of("S1"), 5)));

    List<ActivityRecord> rows = h.records.ofType(ActivityType.CANDIDATE_SEARCHED);
    assertThat(rows).hasSize(2);
    ActivityRecord withJob =
        rows.stream().filter(r -> e.value().equals(r.actorId())).findFirst().orElseThrow();
    ActivityRecord withoutJob =
        rows.stream().filter(r -> e2.value().equals(r.actorId())).findFirst().orElseThrow();
    assertRecord(
        withJob,
        ActivityType.CANDIDATE_SEARCHED,
        ActivityActorType.EMPLOYER,
        e.value(),
        TargetType.JOB_POSTING,
        j.value().toString(),
        null);
    assertThat(withJob.details())
        .containsEntry("resultCount", "12")
        .containsEntry("skillCodes", "S1,S2");
    assertRecord(
        withoutJob,
        ActivityType.CANDIDATE_SEARCHED,
        ActivityActorType.EMPLOYER,
        e2.value(),
        null,
        null,
        null);
    assertThat(withoutJob.details()).containsEntry("resultCount", "5");
    for (ActivityRecord r : rows) {
      assertThat(visibleText(r)).doesNotContain(recruiter.value().toString());
    }
    assertThat(h.signals()).isEmpty();
  }

  // ------------------------------------------------------------------ system events

  @Test
  @DisplayName(
      "T-BC10-A13 T-BC10-U07 AC-BC10-04 AC-BC10-15 #14 MatchGenerated(M, S, J, 80) with consent S = true: MATCH_GENERATED (business), actor SYSTEM with no actorId, target JOB_POSTING J, subject S; logged only, no #37")
  void matchGenerated() {
    h.consent(s, true);

    assertSuccess(h.deliver(new MatchGenerated("match-1", s, j, 80)));

    ActivityRecord r = h.only(ActivityType.MATCH_GENERATED);
    assertRecord(
        r,
        ActivityType.MATCH_GENERATED,
        ActivityActorType.SYSTEM,
        null,
        TargetType.JOB_POSTING,
        j.value().toString(),
        s.value());
    assertThat(r.activityType().business()).isTrue();
    assertThat(h.signals()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-U19 AC-BC10-03 AC-BC10-15 #34 PartnerOnboarded(P, \"Acme Organisation Ltd\"): PARTNER_ONBOARDED, actor SYSTEM, target PARTNER P; the organisation name appears nowhere in the record (INV-BC10-04, XR-25)")
  void partnerOnboarded() {
    PartnerId p = new PartnerId(h.newId());

    assertSuccess(h.deliver(new PartnerOnboarded(p, ORGANIZATION)));

    ActivityRecord r = h.only(ActivityType.PARTNER_ONBOARDED);
    assertRecord(
        r,
        ActivityType.PARTNER_ONBOARDED,
        ActivityActorType.SYSTEM,
        null,
        TargetType.PARTNER,
        p.value().toString(),
        null);
    assertThat(visibleText(r)).doesNotContain("Acme").doesNotContain("Organisation");
    assertThat(h.signals()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC10-01 #45 UserAccountActivated(U, SEEKER / EMPLOYER): USER_ACCOUNT_ACTIVATED, actor SEEKER / EMPLOYER with actorId U, target USER_ACCOUNT U; STAFF is ignored with Success, no record, and logged (Q-BC10-P04)")
  void userAccountActivated() {
    UserAccountId seeker = h.newAccount();
    UserAccountId employer = h.newAccount();
    UserAccountId staff = h.newAccount();

    assertSuccess(
        h.deliver(new UserAccountActivated(seeker, AccountType.SEEKER, h.clock.instant())));
    assertSuccess(
        h.deliver(new UserAccountActivated(employer, AccountType.EMPLOYER, h.clock.instant())));
    try (LogCapture logs = new LogCapture()) {
      assertSuccess(
          h.deliver(new UserAccountActivated(staff, AccountType.STAFF, h.clock.instant())));
      assertThat(logs.warningsContaining(staff.value().toString()))
          .as("the ignored STAFF activation is logged at WARN with the account id")
          .isNotEmpty();
    }

    List<ActivityRecord> rows = h.records.ofType(ActivityType.USER_ACCOUNT_ACTIVATED);
    assertThat(rows).hasSize(2);
    assertRecord(
        rows.stream().filter(r -> seeker.value().equals(r.actorId())).findFirst().orElseThrow(),
        ActivityType.USER_ACCOUNT_ACTIVATED,
        ActivityActorType.SEEKER,
        seeker.value(),
        TargetType.USER_ACCOUNT,
        seeker.value().toString(),
        null);
    assertRecord(
        rows.stream().filter(r -> employer.value().equals(r.actorId())).findFirst().orElseThrow(),
        ActivityType.USER_ACCOUNT_ACTIVATED,
        ActivityActorType.EMPLOYER,
        employer.value(),
        TargetType.USER_ACCOUNT,
        employer.value().toString(),
        null);
    assertThat(rows).noneMatch(r -> staff.value().equals(r.actorId()));
  }

  @Test
  @DisplayName(
      "T-BC10-A15 AC-BC10-02 #43 AccountLocked(U) after #45 UserAccountActivated(U, EMPLOYER): ACCOUNT_LOCKED with actor EMPLOYER, actorId U, target USER_ACCOUNT U (the actor type comes from the stored activation record)")
  void lockedAfterEmployerActivation() {
    UserAccountId u = h.newAccount();
    assertSuccess(h.deliver(new UserAccountActivated(u, AccountType.EMPLOYER, h.clock.instant())));

    assertSuccess(h.deliver(new AccountLocked(u, h.clock.instant())));

    assertRecord(
        h.only(ActivityType.ACCOUNT_LOCKED),
        ActivityType.ACCOUNT_LOCKED,
        ActivityActorType.EMPLOYER,
        u.value(),
        TargetType.USER_ACCOUNT,
        u.value().toString(),
        null);
  }

  @Test
  @DisplayName(
      "Q-BC10-P13 #43 AccountLocked for an account with no stored activation (never seen, or purged after retention) falls back to actor SEEKER; after a SEEKER activation it is SEEKER too")
  void lockedFallsBackToSeeker() {
    UserAccountId unknown = h.newAccount();
    UserAccountId seeker = h.newAccount();
    assertSuccess(
        h.deliver(new UserAccountActivated(seeker, AccountType.SEEKER, h.clock.instant())));

    assertSuccess(h.deliver(new AccountLocked(unknown, h.clock.instant())));
    assertSuccess(h.deliver(new AccountLocked(seeker, h.clock.instant())));

    List<ActivityRecord> locks = h.records.ofType(ActivityType.ACCOUNT_LOCKED);
    assertThat(locks).hasSize(2);
    assertThat(locks)
        .allSatisfy(r -> assertThat(r.actorType()).isEqualTo(ActivityActorType.SEEKER));
    assertThat(locks.stream().map(ActivityRecord::actorId))
        .containsExactlyInAnyOrder(unknown.value(), seeker.value());
  }

  // ------------------------------------------------------------------ AC-BC10-03

  @Test
  @DisplayName(
      "AC-BC10-03 NFR-39 no-PII scan: after one event of every kind (including a partner name and a recruiter id), no stored record and no published signal contains the name, the recruiter id or an e-mail / phone shaped value; #37 has only ids, the signal name, the weight and the time")
  void noPersonalDataAnywhere() {
    UserAccountId recruiter = h.newAccount();
    h.consent(s, true);
    for (EventEnvelope<?> envelope : EverySourceEvent.all(h, s, e, j, recruiter, ORGANIZATION)) {
      assertSuccess(h.deliver(envelope));
    }

    assertThat(h.records.size()).isGreaterThanOrEqualTo(19);
    for (ActivityRecord r : h.all()) {
      assertThat(visibleText(r))
          .doesNotContain("Acme")
          .doesNotContain(recruiter.value().toString())
          .doesNotContainPattern("[\\w.]+@[\\w.]+");
    }
    assertThat(h.signals()).hasSize(7);
    for (BehaviorSignalRecorded signal : h.signals()) {
      assertThat(signal.signalType())
          .isIn("VIEWED", "SAVED", "SEARCHED", "APPLIED", "SHORTLISTED", "ADDED_TO_POOL", "HIRED");
      assertThat(signal.jobSeekerId()).isEqualTo(s);
      assertThat(String.valueOf(signal.jobPostingId()))
          .doesNotContain("Acme")
          .doesNotContain(recruiter.value().toString());
    }
  }
}
