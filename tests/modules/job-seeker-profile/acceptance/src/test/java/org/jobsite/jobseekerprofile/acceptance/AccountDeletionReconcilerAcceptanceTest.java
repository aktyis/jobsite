package org.jobsite.jobseekerprofile.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.EMAIL;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.FIRST;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.LAST;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.MOBILE;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.T0;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.ACT;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.APP;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.CVA;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.DLS;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.IAM;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.JD;
import static org.jobsite.jobseekerprofile.contracts.events.PurgeContext.MR;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher.Published;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.jobseekerprofile.acceptance.support.Codes;
import org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness;
import org.jobsite.jobseekerprofile.acceptance.support.LogCapture;
import org.jobsite.jobseekerprofile.application.query.AccountDeletionAdminDto;
import org.jobsite.jobseekerprofile.application.query.GetAccountDeletionStatusQuery;
import org.jobsite.jobseekerprofile.application.query.ListAccountDeletionsQuery;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionCompleted;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S8 — SAGA-AD-3 and SAGA-AD-4 (admin list): {@code AccountDeletionReconciler.run()} called
 * directly with a {@code MutableClock} (no scheduler): STALLED with missing contexts, 24 h
 * re-publish of #8 under the origin context (Q-BC04-PL-04, Q-BC01-P02), {@code
 * MarkJobSeekerDeleted} backstop, 7-day escalation; {@code ListAccountDeletions} for ADMIN + MFA.
 * Logs are captured through {@code System.Logger} → SLF4J (Q-BC03-PL-08).
 */
@Tag("BC-04")
class AccountDeletionReconcilerAcceptanceTest {

  private static final Duration ACK_TIMEOUT = Duration.ofHours(72);

  private final JobSeekerProfileHarness jsp = new JobSeekerProfileHarness();

  private Page<AccountDeletionAdminDto> list(AccountDeletionState state, Actor actor) {
    return assertSuccess(jsp.bus.ask(new ListAccountDeletionsQuery(state, 0, 20, actor)));
  }

  private AccountDeletionAdminDto row(JobSeekerId id) {
    return list(null, TestActors.admin(true)).items().stream()
        .filter(r -> r.jobSeekerId().equals(id))
        .findFirst()
        .orElseGet(() ->
            list(AccountDeletionState.COMPLETED, TestActors.admin(true)).items().stream()
                .filter(r -> r.jobSeekerId().equals(id))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row for " + id)));
  }

  private AccountDeletionState state(JobSeekerId id) {
    return assertSuccess(jsp.bus.ask(new GetAccountDeletionStatusQuery(id))).state();
  }

  private List<Published> republished() {
    return jsp.events.published().stream()
        .filter(p -> p.event() instanceof AccountDeletionRequested)
        .toList();
  }

  @Test
  @DisplayName(
      "T-BC04-A14 T-SAGA-AccountDeletion-07 AC-BC04-35 AC-BC04-46 AC-BC04-54 IN_PROGRESS with 5 acks (APP, IAM missing) at deadlineAt + 1 min: STALLED; WARN names missing=[APP, IAM] without personal data; gauge 1; a new #8 with the original requestedAt under causation = original #8 id and the original correlation; retryCount 1, lastRetryAt = now")
  void stalled() {
    JobSeekerId id = jsp.givenActiveSeeker();
    EventEnvelope<AccountDeletionRequested> origin = jsp.givenDeletionStarted(id);
    jsp.givenAcks(id, CVA, MR, JD, ACT, DLS);
    Instant now = T0.plus(ACK_TIMEOUT).plus(Duration.ofMinutes(1));
    jsp.clock.set(now);
    jsp.events.clear();

    List<String> lines;
    List<String> warnings;
    try (LogCapture logs = new LogCapture()) {
      jsp.reconciler.run();
      lines = logs.lines();
      warnings = logs.lines("WARN");
    }

    assertThat(state(id)).isEqualTo(AccountDeletionState.STALLED);
    assertThat(warnings)
        .filteredOn(l -> l.contains("missing=[APP, IAM]"))
        .isNotEmpty()
        .allSatisfy(l -> assertThat(l).contains(id.value().toString()));
    assertThat(lines)
        .allSatisfy(l ->
            assertThat(l)
                .doesNotContain(EMAIL)
                .doesNotContain(MOBILE)
                .doesNotContain(FIRST)
                .doesNotContain(LAST));
    assertThat(jsp.metrics.stalledGauge()).isEqualTo(1);
    assertThat(republished())
        .singleElement()
        .satisfies(p -> {
          assertThat(p.event()).isEqualTo(new AccountDeletionRequested(id, T0));
          assertThat(p.context().causationId()).isEqualTo(origin.eventId());
          assertThat(p.context().correlationId()).isEqualTo(origin.correlationId());
          assertThat(p.context().actor()).isEqualTo(Actor.system());
        });
    AccountDeletionAdminDto r = row(id);
    assertThat(r.retryCount()).isEqualTo(1);
    assertThat(r.lastRetryAt()).isEqualTo(now);
    assertThat(r.missingContexts()).containsExactlyInAnyOrder(APP, IAM);

    // B-1: the re-published #8 comes back to BC-04's own start handler (BC-04 subscribes to its
    // own #8, package §8.2): it must not reset the process (state, acks, deadline, origin ids).
    Published again = republished().get(0);
    assertSuccess(
        jsp.deliverStart(
            jsp.envelopes.envelope(
                (AccountDeletionRequested) again.event(),
                again.context().correlationId(),
                again.context().causationId())));
    AccountDeletionAdminDto afterRedelivery = row(id);
    assertThat(afterRedelivery.state()).isEqualTo(AccountDeletionState.STALLED);
    assertThat(afterRedelivery.acknowledgedContexts())
        .containsExactlyInAnyOrder(CVA, MR, JD, ACT, DLS);
    assertThat(afterRedelivery.retryCount()).isEqualTo(1);
    assertThat(afterRedelivery.requestedAt()).isEqualTo(T0);
    assertThat(afterRedelivery.deadlineAt()).isEqualTo(T0.plus(ACK_TIMEOUT));
    assertThat(afterRedelivery.legalDeadlineAt()).isEqualTo(T0.plus(Duration.ofDays(30)));

    jsp.events.clear();
    jsp.clock.set(now.plus(Duration.ofHours(24)));
    jsp.reconciler.run();
    assertThat(republished())
        .as("the next re-publish still points at the ORIGINAL #8 (Q-BC04-PL-04)")
        .singleElement()
        .satisfies(p -> {
          assertThat(p.context().causationId()).isEqualTo(origin.eventId());
          assertThat(p.context().correlationId()).isEqualTo(origin.correlationId());
        });
    assertThat(row(id).retryCount()).isEqualTo(2);
  }

  @Test
  @DisplayName("AC-BC04-46 before the deadline the reconciler leaves the process alone: no #8")
  void notYetOverdue() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);
    jsp.clock.set(T0.plus(ACK_TIMEOUT).minus(Duration.ofMinutes(1)));
    jsp.events.clear();

    jsp.reconciler.run();

    assertThat(state(id)).isEqualTo(AccountDeletionState.STARTED);
    assertThat(republished()).isEmpty();
    assertThat(row(id).retryCount()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC04-A25 T-SAGA-AccountDeletion-08 AC-BC04-46 STALLED with lastRetryAt = now − 2 h: no new #8 (24 h spacing); at lastRetryAt + 24 h: exactly one #8 and retryCount + 1")
  void republishSpacing() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);
    Instant firstRetry = T0.plus(ACK_TIMEOUT).plus(Duration.ofMinutes(1));
    jsp.clock.set(firstRetry);
    jsp.reconciler.run();
    assertThat(row(id).retryCount()).isEqualTo(1);
    jsp.events.clear();

    jsp.clock.set(firstRetry.plus(Duration.ofHours(2)));
    jsp.reconciler.run();
    assertThat(republished()).isEmpty();
    assertThat(row(id).retryCount()).isEqualTo(1);

    jsp.clock.set(firstRetry.plus(Duration.ofHours(24)));
    jsp.reconciler.run();
    assertThat(republished()).hasSize(1);
    assertThat(row(id).retryCount()).isEqualTo(2);
    assertThat(row(id).lastRetryAt()).isEqualTo(firstRetry.plus(Duration.ofHours(24)));
    assertThat(state(id)).isEqualTo(AccountDeletionState.STALLED);
  }

  @Test
  @DisplayName(
      "T-BC04-A15 T-SAGA-AccountDeletion-11 AC-BC04-53 process COMPLETED but the seeker still DELETION_REQUESTED (own #53 not processed): the reconciler sends MarkJobSeekerDeleted → DELETED; no second #53")
  void backstop() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);
    jsp.givenAcks(id, CVA, MR, JD, ACT, APP, IAM, DLS);
    assertThat(jsp.seekers.get(id).accountStatus()).isEqualTo(AccountStatus.DELETION_REQUESTED);
    jsp.clock.advance(Duration.ofMinutes(15));
    jsp.events.clear();

    jsp.reconciler.run();

    assertThat(jsp.seekers.get(id).accountStatus()).isEqualTo(AccountStatus.DELETED);
    assertThat(jsp.seekers.get(id).contact()).isNull();
    assertThat(jsp.events.eventsOfType(AccountDeletionCompleted.class)).isEmpty();
    assertThat(state(id)).isEqualTo(AccountDeletionState.COMPLETED);

    jsp.reconciler.run();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC04-A32 T-SAGA-AccountDeletion-09 AC-BC04-54 STALLED at requestedAt + 7 d + 1 min, reconciler run twice: escalatedAt set once, exactly one ERROR naming the seeker, missing contexts and legalDeadlineAt = requestedAt + 30 d, counter +1 once; still STALLED")
  void escalation() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);
    jsp.givenAcks(id, CVA, DLS);
    Instant firstRun = T0.plus(Duration.ofDays(7)).plus(Duration.ofMinutes(1));
    jsp.clock.set(firstRun);

    List<String> lines;
    List<String> errors;
    try (LogCapture logs = new LogCapture()) {
      jsp.reconciler.run();
      jsp.clock.advance(Duration.ofMinutes(15));
      jsp.reconciler.run();
      lines = logs.lines();
      errors = logs.lines("ERROR");
    }

    String legalDeadline = T0.plus(Duration.ofDays(30)).toString();
    assertThat(errors)
        .as("exactly one escalation ERROR over both runs")
        .singleElement()
        .satisfies(l ->
            assertThat(l)
                .contains(id.value().toString())
                .contains("missing=[MR, JD, ACT, APP, IAM]")
                .contains(legalDeadline));
    assertThat(lines)
        .allSatisfy(l ->
            assertThat(l)
                .doesNotContain(EMAIL)
                .doesNotContain(MOBILE)
                .doesNotContain(FIRST)
                .doesNotContain(LAST));
    assertThat(jsp.metrics.escalatedCounter()).isEqualTo(1);
    AccountDeletionAdminDto r = row(id);
    assertThat(r.escalatedAt()).isEqualTo(firstRun);
    assertThat(r.legalDeadlineAt()).isEqualTo(T0.plus(Duration.ofDays(30)));
    assertThat(r.state()).isEqualTo(AccountDeletionState.STALLED);
  }

  @Test
  @DisplayName(
      "T-SAGA-AccountDeletion-09 AC-BC04-54 boundary: at requestedAt + 7 d − 1 min the STALLED process is not escalated (no ERROR, counter 0, escalatedAt null)")
  void notYetEscalated() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);
    jsp.clock.set(T0.plus(Duration.ofDays(7)).minus(Duration.ofMinutes(1)));

    List<String> errors;
    try (LogCapture logs = new LogCapture()) {
      jsp.reconciler.run();
      errors = logs.lines("ERROR");
    }

    assertThat(state(id)).isEqualTo(AccountDeletionState.STALLED);
    assertThat(row(id).escalatedAt()).isNull();
    assertThat(jsp.metrics.escalatedCounter()).isZero();
    assertThat(errors).isEmpty();
  }

  @Test
  @DisplayName("AC-BC04-54 a COMPLETED process older than 7 d is never escalated or re-published")
  void completedNeverEscalated() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);
    jsp.givenAcks(id, CVA, MR, JD, ACT, APP, IAM, DLS);
    jsp.clock.set(T0.plus(Duration.ofDays(8)));
    jsp.reconciler.run();
    jsp.events.clear();

    jsp.reconciler.run();

    assertThat(state(id)).isEqualTo(AccountDeletionState.COMPLETED);
    assertThat(row(id).escalatedAt()).isNull();
    assertThat(jsp.metrics.escalatedCounter()).isZero();
    assertThat(republished()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC04-A33 T-SAGA-AccountDeletion-12 AC-BC04-55 2 STALLED processes (one escalated) and 1 IN_PROGRESS: ListAccountDeletions(STALLED) as ADMIN+MFA returns the 2 with missingContexts, retryCount, escalatedAt, legalDeadlineAt = requestedAt + 30 d; IDs, enums and timestamps only")
  void adminList() {
    JobSeekerId a = jsp.givenActiveSeeker("a@example.ps", "+970599000001");
    jsp.givenDeletionStarted(a);
    jsp.givenAcks(a, CVA);
    jsp.clock.set(T0.plus(Duration.ofDays(3)));
    JobSeekerId b = jsp.givenActiveSeeker("b@example.ps", "+970599000002");
    jsp.givenDeletionStarted(b);
    jsp.clock.set(T0.plus(Duration.ofDays(6)));
    JobSeekerId c = jsp.givenActiveSeeker("c@example.ps", "+970599000003");
    jsp.givenDeletionStarted(c);
    jsp.givenAcks(c, IAM);
    Instant now = T0.plus(Duration.ofDays(7)).plus(Duration.ofMinutes(1));
    jsp.clock.set(now);
    jsp.reconciler.run();

    Page<AccountDeletionAdminDto> page = list(AccountDeletionState.STALLED, TestActors.admin(true));

    assertThat(page.totalItems()).isEqualTo(2);
    assertThat(page.items()).extracting(AccountDeletionAdminDto::jobSeekerId).containsExactly(a, b);
    AccountDeletionAdminDto ra = page.items().get(0);
    assertThat(ra.escalatedAt()).isEqualTo(now);
    assertThat(ra.retryCount()).isEqualTo(1);
    assertThat(ra.lastRetryAt()).isEqualTo(now);
    assertThat(ra.requestedAt()).isEqualTo(T0);
    assertThat(ra.deadlineAt()).isEqualTo(T0.plus(ACK_TIMEOUT));
    assertThat(ra.legalDeadlineAt()).isEqualTo(T0.plus(Duration.ofDays(30)));
    assertThat(ra.acknowledgedContexts()).containsExactly(CVA);
    assertThat(ra.missingContexts()).containsExactlyInAnyOrder(MR, JD, ACT, APP, IAM, DLS);
    AccountDeletionAdminDto rb = page.items().get(1);
    assertThat(rb.escalatedAt()).isNull();
    assertThat(rb.missingContexts()).hasSize(7);
    assertThat(rb.legalDeadlineAt()).isEqualTo(T0.plus(Duration.ofDays(33)));
    assertThat(state(c)).isEqualTo(AccountDeletionState.IN_PROGRESS);
    assertThat(list(null, TestActors.admin(true)).items()).hasSize(3);
  }

  @Test
  @DisplayName(
      "T-BC04-A33 T-SAGA-AccountDeletion-12 AC-BC04-55 ListAccountDeletions as JOB_SEEKER → COMMON_FORBIDDEN; ADMIN without MFA → COMMON_MFA_REQUIRED; size 101 → COMMON_VALIDATION_FAILED")
  void adminListGuards() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.givenDeletionStarted(id);

    assertFailure(
        jsp.bus.ask(
            new ListAccountDeletionsQuery(
                AccountDeletionState.STALLED, 0, 20, JobSeekerProfileHarness.seekerActor(id))),
        Codes.COMMON_FORBIDDEN,
        ErrorKind.FORBIDDEN);
    assertFailure(
        jsp.bus.ask(new ListAccountDeletionsQuery(null, 0, 20, TestActors.admin(false))),
        Codes.COMMON_MFA_REQUIRED,
        ErrorKind.FORBIDDEN);
    assertFailure(
        jsp.bus.ask(new ListAccountDeletionsQuery(null, 0, 101, TestActors.admin(true))),
        Codes.COMMON_VALIDATION_FAILED,
        ErrorKind.VALIDATION);
  }
}
