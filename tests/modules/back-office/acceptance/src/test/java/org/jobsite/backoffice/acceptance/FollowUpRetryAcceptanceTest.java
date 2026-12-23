package org.jobsite.backoffice.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertEvent;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import org.jobsite.backoffice.acceptance.support.BackOfficeHarness;
import org.jobsite.backoffice.acceptance.support.Codes;
import org.jobsite.backoffice.acceptance.support.LogCapture;
import org.jobsite.backoffice.application.BackOfficeApplicationModule;
import org.jobsite.backoffice.application.command.BanEmployer;
import org.jobsite.backoffice.application.command.DeactivateJobSeeker;
import org.jobsite.backoffice.application.command.ReinstateEmployer;
import org.jobsite.backoffice.application.process.AdminFollowUpRetrier;
import org.jobsite.backoffice.application.query.AdminFollowUpView;
import org.jobsite.backoffice.application.query.ListAdminFollowUps;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AdminFollowUp;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.model.FollowUpStatus;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S5 (SAGA-MA-1): the IAM follow-up retry (Q-SAGA-03, INV-BC14-14): T-BC14-A39, A40, A41, A44
 * (T-SAGA-ModerationAction-05 = A39, -06 = A40). The employer E has the members O and R; BC-01 is
 * down for R.
 */
class FollowUpRetryAcceptanceTest {

  private static final Duration FIVE_MINUTES = Duration.ofMinutes(5);

  private BackOfficeHarness h;
  private EmployerId employer;
  private UserAccountId owner;
  private UserAccountId recruiter;
  private AdminId admin;

  @BeforeEach
  void setUp() {
    h = new BackOfficeHarness();
    employer = h.newEmployer();
    owner = h.newUser();
    recruiter = h.newUser();
    h.employers.members(employer, owner, recruiter);
    admin = BackOfficeHarness.adminOf(h.admin);
  }

  private CompositeAdminActionResult banWithRecruiterDown() {
    h.identity.failing(
        "disableUserAccount", recruiter, Error.unavailable(Codes.IAM_UNAVAILABLE, "IAM down."));
    return assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));
  }

  private AdminFollowUp onlyFollowUp(CompositeAdminActionResult banned) {
    List<AdminFollowUp> rows = h.followUps.forCorrelation(banned.correlationId());
    assertThat(rows).hasSize(1);
    return rows.get(0);
  }

  private long disableCallsFor(UserAccountId user) {
    return h.calls.of("identity.disableUserAccount").stream()
        .filter(c -> c.arg(0).equals(user))
        .count();
  }

  // ------------------------------------------------------------------ A39

  @Test
  @DisplayName(
      "T-BC14-A39 T-SAGA-ModerationAction-05 AC-BC14-30 INV-BC14-14 the ban is accepted, O is disabled, BC-01 is down for R: R's step is audited REJECTED and exactly one PENDING follow-up (correlation id, DISABLE_USER_ACCOUNT, R) exists, due in 5 minutes, carrying the original admin and the reason code \"BANNED\"")
  void failedIamStepIsStoredOnce() {
    CompositeAdminActionResult banned = banWithRecruiterDown();

    assertThat(h.identity.isDisabled(owner)).isTrue();
    AdminAuditEntry failedStep = h.audit.byAction(AdminAction.DISABLE_USER_ACCOUNT).get(1);
    assertThat(failedStep.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(failedStep.targetId()).isEqualTo(recruiter.value().toString());
    assertThat(h.followUps.all()).as("O's accepted step is not stored").hasSize(1);
    AdminFollowUp followUp = onlyFollowUp(banned);
    assertThat(followUp.status()).isEqualTo(FollowUpStatus.PENDING);
    assertThat(followUp.action()).isEqualTo(AdminAction.DISABLE_USER_ACCOUNT);
    assertThat(followUp.targetUserAccountId()).isEqualTo(recruiter);
    assertThat(followUp.reasonCode()).isEqualTo("BANNED");
    assertThat(followUp.adminId()).isEqualTo(admin);
    assertThat(followUp.correlationId()).isEqualTo(banned.correlationId());
    assertThat(followUp.attempts()).isZero();
    assertThat(followUp.createdAt()).isEqualTo(h.clock.instant());
    assertThat(followUp.nextAttemptAt()).isEqualTo(h.clock.instant().plus(FIVE_MINUTES));
  }

  @Test
  @DisplayName(
      "T-BC14-A39 INV-BC14-14 a failing retry does not add a row: still one follow-up for the step after a second failure")
  void secondFailureDoesNotAddARow() {
    CompositeAdminActionResult banned = banWithRecruiterDown();
    h.clock.advance(FIVE_MINUTES);

    h.retrier.run();

    assertThat(h.followUps.forCorrelation(banned.correlationId())).hasSize(1);
    assertThat(h.followUps.all()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC14-A39 INV-BC14-14 a business rejection (BC-01: account not found) is audited REJECTED but not retried: no follow-up is stored")
  void businessRejectionIsNotStored() {
    h.identity.failing(
        "disableUserAccount", recruiter, Error.notFound(Codes.IAM_NOT_FOUND, "No such account."));

    assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));

    assertThat(h.audit.byAction(AdminAction.DISABLE_USER_ACCOUNT).get(1).outcome())
        .isEqualTo(ActionOutcome.REJECTED);
    assertThat(h.followUps.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A39 INV-BC14-14 only IAM follow-up steps are stored: an UNAVAILABLE answer of the owner step itself (BC-05 ban) is audited but stores no follow-up")
  void ownerStepFailureIsNotAFollowUp() {
    h.employers.failing("ban", employer, Error.unavailable("EMPLOYER_UNAVAILABLE", "Down."));

    assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));

    assertThat(h.audit.only().outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(h.followUps.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A39 INV-BC14-14 a failed enable after a reinstatement is stored as ENABLE_USER_ACCOUNT without a reason code; a failed disable after a seeker deactivation carries \"DEACTIVATED_BY_ADMIN\" and the seeker's account")
  void enableAndSeekerFollowUps() {
    h.identity.failing(
        "enableUserAccount", recruiter, Error.unavailable(Codes.IAM_UNAVAILABLE, "IAM down."));
    CompositeAdminActionResult reinstated =
        assertSuccess(h.bus.send(new ReinstateEmployer(employer, h.admin)));
    AdminFollowUp enable = onlyFollowUp(reinstated);
    assertThat(enable.action()).isEqualTo(AdminAction.ENABLE_USER_ACCOUNT);
    assertThat(enable.targetUserAccountId()).isEqualTo(recruiter);
    assertThat(enable.reasonCode()).isNull();

    JobSeekerId seeker = h.newSeeker();
    h.identity.failing(
        "disableUserAccount",
        new UserAccountId(seeker.value()),
        Error.unavailable(Codes.IAM_UNAVAILABLE, "IAM down."));
    CompositeAdminActionResult deactivated =
        assertSuccess(h.bus.send(new DeactivateJobSeeker(seeker, "spam", h.admin)));
    AdminFollowUp disable = onlyFollowUp(deactivated);
    assertThat(disable.action()).isEqualTo(AdminAction.DISABLE_USER_ACCOUNT);
    assertThat(disable.targetUserAccountId()).isEqualTo(new UserAccountId(seeker.value()));
    assertThat(disable.reasonCode()).isEqualTo("DEACTIVATED_BY_ADMIN");
  }

  // ------------------------------------------------------------------ A40

  @Test
  @DisplayName(
      "T-BC14-A40 T-SAGA-ModerationAction-06 AC-BC14-30 BC-01 recovers: the retrier disables R (original admin, reason code \"BANNED\"), the follow-up is DONE, exactly one ACCEPTED DISABLE_USER_ACCOUNT entry for R is audited with the original admin and the original correlation id, and one #38 is published")
  void retrySucceeds() {
    CompositeAdminActionResult banned = banWithRecruiterDown();
    AdminFollowUp followUp = onlyFollowUp(banned);
    h.clock.advance(FIVE_MINUTES);
    h.identity.heal();
    h.events.clear();
    long callsBefore = disableCallsFor(recruiter);

    h.retrier.run();

    assertThat(disableCallsFor(recruiter)).as("one retry call for R").isEqualTo(callsBefore + 1);
    org.jobsite.backoffice.acceptance.support.CallLog.Call retry =
        h.calls.of("identity.disableUserAccount").getLast();
    assertThat(retry.args()).containsExactly(recruiter, admin, "BANNED");
    assertThat(h.identity.isDisabled(recruiter)).isTrue();
    AdminFollowUp done = h.followUps.findById(followUp.id()).orElseThrow();
    assertThat(done.status()).isEqualTo(FollowUpStatus.DONE);
    List<AdminAuditEntry> accepted =
        h.audit.byAction(AdminAction.DISABLE_USER_ACCOUNT).stream()
            .filter(e ->
                e.targetId().equals(recruiter.value().toString())
                    && e.outcome() == ActionOutcome.ACCEPTED)
            .toList();
    assertThat(accepted).hasSize(1);
    AdminAuditEntry entry = accepted.get(0);
    assertThat(entry.adminId()).isEqualTo(admin);
    assertThat(entry.correlationId()).isEqualTo(banned.correlationId());
    assertThat(entry.at()).isEqualTo(h.clock.instant());
    assertEvent(h, entry);
    assertThat(h.recorded()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC14-A40 AC-BC14-30 the retry cadence is 5 minutes: a failing retry leaves the follow-up PENDING with attempts 1 and the next attempt 5 minutes later; before that time the retrier does not call BC-01; at that time it tries again (attempts 2)")
  void retryCadence() {
    banWithRecruiterDown();
    h.clock.advance(FIVE_MINUTES);

    h.retrier.run();

    AdminFollowUp followUp = h.followUps.all().get(0);
    assertThat(followUp.status()).isEqualTo(FollowUpStatus.PENDING);
    assertThat(followUp.attempts()).isOne();
    assertThat(followUp.nextAttemptAt()).isEqualTo(h.clock.instant().plus(FIVE_MINUTES));
    assertThat(followUp.lastError()).isEqualTo(Codes.IAM_UNAVAILABLE);
    long afterFirst = disableCallsFor(recruiter);

    h.clock.advance(FIVE_MINUTES.minusSeconds(1));
    h.retrier.run();
    assertThat(disableCallsFor(recruiter)).as("not due yet").isEqualTo(afterFirst);
    assertThat(h.followUps.all().get(0).attempts()).isOne();

    h.clock.advance(Duration.ofSeconds(1));
    h.retrier.run();
    assertThat(disableCallsFor(recruiter)).as("due now").isEqualTo(afterFirst + 1);
    assertThat(h.followUps.all().get(0).attempts()).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC14-A40 AC-BC14-30 one minute before 24 hours a failing retry is only rescheduled: PENDING, no ERROR log")
  void notGivenUpBeforeTwentyFourHours() {
    banWithRecruiterDown();
    h.clock.advance(Duration.ofHours(24).minusMinutes(1));

    try (LogCapture log = new LogCapture()) {
      h.retrier.run();

      assertThat(h.followUps.all().get(0).status()).isEqualTo(FollowUpStatus.PENDING);
      assertThat(log.lines()).noneMatch(l -> l.level().equals("ERROR"));
    }
  }

  @Test
  @DisplayName(
      "T-BC14-A40 T-SAGA-ModerationAction-06 AC-BC14-30 still failing exactly at createdAt + 24 h: the follow-up is GAVE_UP with one ERROR log (correlation id, action, target id); a later run does not retry it, logs nothing more and the admin list GAVE_UP shows it with the error code only")
  void givenUpAfterTwentyFourHours() {
    CompositeAdminActionResult banned = banWithRecruiterDown();
    AdminFollowUp followUp = onlyFollowUp(banned);
    h.clock.advance(Duration.ofHours(24));

    try (LogCapture log = new LogCapture()) {
      h.retrier.run();

      AdminFollowUp given = h.followUps.findById(followUp.id()).orElseThrow();
      assertThat(given.status()).isEqualTo(FollowUpStatus.GAVE_UP);
      List<LogCapture.Line> errors =
          log.lines().stream().filter(l -> l.level().equals("ERROR")).toList();
      assertThat(errors).hasSize(1);
      assertThat(errors.get(0).message())
          .contains(banned.correlationId().toString())
          .contains(recruiter.value().toString())
          .contains("DISABLE_USER_ACCOUNT");
      long calls = disableCallsFor(recruiter);

      h.clock.advance(Duration.ofHours(1));
      h.retrier.run();

      assertThat(disableCallsFor(recruiter))
          .as("a given-up follow-up is not retried")
          .isEqualTo(calls);
      assertThat(log.lines().stream().filter(l -> l.level().equals("ERROR")).count())
          .as("ERROR once")
          .isOne();
    }
    Page<AdminFollowUpView> list =
        assertSuccess(h.bus.ask(new ListAdminFollowUps(FollowUpStatus.GAVE_UP, 0, 20, h.admin)));
    assertThat(list.items()).hasSize(1);
    AdminFollowUpView view = list.items().get(0);
    assertThat(view.id()).isEqualTo(followUp.id());
    assertThat(view.correlationId()).isEqualTo(banned.correlationId());
    assertThat(view.action()).isEqualTo("DISABLE_USER_ACCOUNT");
    assertThat(view.targetUserAccountId()).isEqualTo(recruiter.value());
    assertThat(view.adminId()).isEqualTo(admin.value());
    assertThat(view.status()).isEqualTo("GAVE_UP");
    assertThat(view.attempts()).as("one failed retry before the give-up").isEqualTo(1);
    assertThat(view.lastErrorCode()).isEqualTo(Codes.IAM_UNAVAILABLE);
    assertThat(view.createdAt()).isEqualTo(followUp.createdAt());
  }

  @Test
  @DisplayName(
      "T-BC14-A40 AC-BC14-30 a recovery at exactly createdAt + 24 h still counts as success: the follow-up is DONE, not GAVE_UP, and nothing is logged at ERROR")
  void successAtTheDeadlineIsDone() {
    CompositeAdminActionResult banned = banWithRecruiterDown();
    AdminFollowUp followUp = onlyFollowUp(banned);
    h.clock.advance(Duration.ofHours(24));
    h.identity.heal();

    try (LogCapture log = new LogCapture()) {
      h.retrier.run();

      assertThat(h.followUps.findById(followUp.id()).orElseThrow().status())
          .isEqualTo(FollowUpStatus.DONE);
      assertThat(log.lines()).noneMatch(l -> l.level().equals("ERROR"));
    }
  }

  // ------------------------------------------------------------------ A41

  @Test
  @DisplayName(
      "T-BC14-A41 AC-BC14-30 a follow-up whose next attempt is in the future and a DONE one are not touched: no BC-01 call for either, attempts unchanged")
  void futureAndDoneFollowUpsAreLeftAlone() {
    // follow-up 1 (R of employer 1) is created now and due in 5 minutes
    CompositeAdminActionResult first = banWithRecruiterDown();
    AdminFollowUp future = onlyFollowUp(first);
    // follow-up 2 (R2 of employer 2) is created 4 minutes later and due 9 minutes after follow-up 1
    h.clock.advance(Duration.ofMinutes(4));
    EmployerId employer2 = h.newEmployer();
    UserAccountId r2 = h.newUser();
    h.employers.members(employer2, r2);
    h.identity.failing(
        "disableUserAccount", r2, Error.unavailable(Codes.IAM_UNAVAILABLE, "IAM down."));
    CompositeAdminActionResult secondBan =
        assertSuccess(h.bus.send(new BanEmployer(employer2, "fraud", h.admin)));
    AdminFollowUp other = onlyFollowUp(secondBan);

    // 5 minutes after follow-up 1 was created: it is due and BC-01 has recovered for R; follow-up 2
    // is not due
    h.clock.advance(Duration.ofMinutes(1));
    h.identity.heal("disableUserAccount", recruiter);
    long r1Before = disableCallsFor(recruiter);
    long r2Before = disableCallsFor(r2);

    h.retrier.run();

    assertThat(h.followUps.findById(future.id()).orElseThrow().status())
        .isEqualTo(FollowUpStatus.DONE);
    assertThat(disableCallsFor(recruiter)).isEqualTo(r1Before + 1);
    assertThat(disableCallsFor(r2)).as("follow-up 2 is not due").isEqualTo(r2Before);
    assertThat(h.followUps.findById(other.id()).orElseThrow().attempts()).isZero();

    // a minute later: the DONE follow-up is not retried, follow-up 2 is still not due
    h.clock.advance(Duration.ofMinutes(1));
    long r1After = disableCallsFor(recruiter);
    h.retrier.run();
    assertThat(disableCallsFor(recruiter)).as("a DONE follow-up is not retried").isEqualTo(r1After);
    assertThat(disableCallsFor(r2)).isEqualTo(r2Before);
    assertThat(h.followUps.findById(other.id()).orElseThrow().attempts()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A41 AC-BC14-30 the batch size limits one run: with a batch of 2 and three due follow-ups one run attempts exactly two of them, the next run the third")
  void batchLimitsOneRun() {
    for (int i = 0; i < 3; i++) {
      EmployerId e = h.newEmployer();
      UserAccountId r = h.newUser();
      h.employers.members(e, r);
      h.identity.failing(
          "disableUserAccount", r, Error.unavailable(Codes.IAM_UNAVAILABLE, "IAM down."));
      assertSuccess(h.bus.send(new BanEmployer(e, "fraud", h.admin)));
      h.clock.advance(Duration.ofSeconds(1));
    }
    h.clock.advance(Duration.ofHours(1));
    AdminFollowUpRetrier small =
        BackOfficeApplicationModule.followUpRetrier(
            h.deps, h.bus, BackOfficeHarness.RETRY_INTERVAL, BackOfficeHarness.GIVE_UP_AFTER, 2);
    int before = h.calls.count("identity.disableUserAccount");

    small.run();

    assertThat(h.calls.count("identity.disableUserAccount") - before).isEqualTo(2);
    assertThat(h.followUps.all().stream().filter(f -> f.attempts() == 1)).hasSize(2);

    small.run();

    assertThat(h.followUps.all().stream().filter(f -> f.attempts() >= 1)).hasSize(3);
  }

  // ------------------------------------------------------------------ A44

  @Test
  @DisplayName(
      "T-BC14-A44 AC-BC14-30 ListAdminFollowUps(GAVE_UP) as ADMIN lists the given-up rows only; without a status all rows; a VERIFICATION_OFFICER is COMMON_FORBIDDEN; paging is validated")
  void listFollowUps() {
    banWithRecruiterDown();
    AdminFollowUp pending = h.followUps.all().get(0);
    // a second follow-up that is given up
    EmployerId employer2 = h.newEmployer();
    UserAccountId r2 = h.newUser();
    h.employers.members(employer2, r2);
    h.identity.failing(
        "disableUserAccount", r2, Error.unavailable(Codes.IAM_UNAVAILABLE, "IAM down."));
    CompositeAdminActionResult secondBan =
        assertSuccess(h.bus.send(new BanEmployer(employer2, "fraud", h.admin)));
    AdminFollowUp doomed = onlyFollowUp(secondBan);
    h.clock.advance(Duration.ofHours(24));
    h.retrier.run();
    // both follow-ups were created at the same instant and are given up by the same run
    List<AdminFollowUp> all = h.followUps.all();
    assertThat(all).hasSize(2);
    assertThat(all).allMatch(f -> f.status() == FollowUpStatus.GAVE_UP);

    Page<AdminFollowUpView> gaveUp =
        assertSuccess(h.bus.ask(new ListAdminFollowUps(FollowUpStatus.GAVE_UP, 0, 20, h.admin)));
    Page<AdminFollowUpView> everything =
        assertSuccess(h.bus.ask(new ListAdminFollowUps(null, 0, 20, h.admin)));
    Page<AdminFollowUpView> pendingOnly =
        assertSuccess(h.bus.ask(new ListAdminFollowUps(FollowUpStatus.PENDING, 0, 20, h.admin)));

    assertThat(gaveUp.items())
        .extracting(AdminFollowUpView::id)
        .containsExactlyInAnyOrder(pending.id(), doomed.id());
    assertThat(gaveUp.totalItems()).isEqualTo(2);
    assertThat(everything.items()).hasSize(2);
    assertThat(pendingOnly.items()).isEmpty();
    assertFailure(
        h.bus.ask(new ListAdminFollowUps(FollowUpStatus.GAVE_UP, 0, 20, h.officer)),
        Codes.FORBIDDEN,
        ErrorKind.FORBIDDEN);
    assertFailure(
        h.bus.ask(new ListAdminFollowUps(null, -1, 20, h.admin)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.ask(new ListAdminFollowUps(null, 0, 101, h.admin)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);
  }

  @Test
  @DisplayName(
      "T-BC14-A44 AC-BC14-30 the list view carries the error code only, never a message: lastErrorCode is the owner's code")
  void listCarriesCodesOnly() {
    banWithRecruiterDown();
    h.clock.advance(FIVE_MINUTES);
    h.retrier.run();

    Page<AdminFollowUpView> page =
        assertSuccess(h.bus.ask(new ListAdminFollowUps(FollowUpStatus.PENDING, 0, 20, h.admin)));

    assertThat(page.items()).hasSize(1);
    assertThat(page.items().get(0).lastErrorCode()).isEqualTo(Codes.IAM_UNAVAILABLE);
    assertThat(page.items().get(0).attempts()).isOne();
    assertThat(page.items().get(0).nextAttemptAt()).isEqualTo(h.clock.instant().plus(FIVE_MINUTES));
  }
}
