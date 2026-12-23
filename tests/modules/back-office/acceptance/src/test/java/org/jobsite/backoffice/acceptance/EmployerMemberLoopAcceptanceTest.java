package org.jobsite.backoffice.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertEntry;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.backoffice.acceptance.support.BackOfficeHarness;
import org.jobsite.backoffice.acceptance.support.CallLog;
import org.jobsite.backoffice.acceptance.support.Codes;
import org.jobsite.backoffice.application.command.BanEmployer;
import org.jobsite.backoffice.application.command.DeactivateEmployer;
import org.jobsite.backoffice.application.command.DeactivateJobSeeker;
import org.jobsite.backoffice.application.command.ModerateJobPosting;
import org.jobsite.backoffice.application.command.ReactivateJobSeeker;
import org.jobsite.backoffice.application.command.ReinstateEmployer;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AdminFollowUp;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.model.FollowUpStatus;
import org.jobsite.backoffice.domain.model.ModerationDecision;
import org.jobsite.backoffice.domain.model.ModerationReasonCode;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Phase 5 change B1 (P3-PH5-B, package erratum 2026-12-23, INV-BC14-12, AdminActionChain, C-3): the
 * owner step (BC-05) still stops the employer chain when it is rejected (A31); the per-member IAM
 * steps are independent. An UNAVAILABLE member step is audited REJECTED and stored as exactly one
 * follow-up per member; any other rejection is audited REJECTED and reported without a follow-up
 * (A39). The command stays a Success with the per-member outcomes in its steps. The employer E has
 * three members M1, M2, M3 (in this order). T-BC14-B1-01 .. B1-12.
 */
class EmployerMemberLoopAcceptanceTest {

  private static final Duration FIVE_MINUTES = Duration.ofMinutes(5);

  private BackOfficeHarness h;
  private EmployerId employer;
  private UserAccountId m1;
  private UserAccountId m2;
  private UserAccountId m3;
  private AdminId admin;

  @BeforeEach
  void setUp() {
    h = new BackOfficeHarness();
    employer = h.newEmployer();
    m1 = h.newUser();
    m2 = h.newUser();
    m3 = h.newUser();
    h.employers.members(employer, m1, m2, m3);
    admin = BackOfficeHarness.adminOf(h.admin);
  }

  private Error down() {
    return Error.unavailable(Codes.IAM_UNAVAILABLE, "IAM down.");
  }

  private Error missing() {
    return Error.notFound(Codes.IAM_NOT_FOUND, "No such account.");
  }

  private List<UserAccountId> callTargets(String key) {
    return h.calls.of(key).stream().map(c -> (UserAccountId) c.arg(0)).toList();
  }

  private AdminAuditEntry entryFor(AdminAction action, UserAccountId user) {
    List<AdminAuditEntry> hits =
        h.audit.byAction(action).stream()
            .filter(e -> e.targetId().equals(user.value().toString()))
            .toList();
    assertThat(hits).as("%s entries of %s", action, user).hasSize(1);
    return hits.get(0);
  }

  private Set<UserAccountId> followUpTargets(CompositeAdminActionResult result) {
    return h.followUps.forCorrelation(result.correlationId()).stream()
        .map(AdminFollowUp::targetUserAccountId)
        .collect(Collectors.toSet());
  }

  private void assertRejectedMember(
      CompositeAdminActionResult result,
      AdminAction action,
      UserAccountId user,
      String code,
      ErrorKind kind,
      int stepIndex) {
    AdminAuditEntry entry = entryFor(action, user);
    assertEntry(
        h,
        entry,
        h.admin,
        action,
        AuditTargetType.USER_ACCOUNT,
        user.value().toString(),
        ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo(code);
    assertThat(result.steps().get(stepIndex).auditEntryId()).isEqualTo(entry.id());
    assertThat(result.steps().get(stepIndex).outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(result.steps().get(stepIndex).ownerErrorKind()).isEqualTo(kind);
  }

  private void assertAcceptedMember(
      CompositeAdminActionResult result, AdminAction action, UserAccountId user, int stepIndex) {
    AdminAuditEntry entry = entryFor(action, user);
    assertEntry(
        h,
        entry,
        h.admin,
        action,
        AuditTargetType.USER_ACCOUNT,
        user.value().toString(),
        ActionOutcome.ACCEPTED);
    assertThat(result.steps().get(stepIndex).auditEntryId()).isEqualTo(entry.id());
  }

  // ------------------------------------------------------------------ B1-01

  @Test
  @DisplayName(
      "T-BC14-B1-01 AC-BC14-07 INV-BC14-12 INV-BC14-14 BanEmployer(E) with members [M1, M2, M3], BC-01 down for M1 only: M2 and M3 are still disabled (calls in member order, all three tried); exactly one PENDING follow-up (for M1); four audit entries of one correlation id (ban ACCEPTED, M1 REJECTED with the IAM code, M2 and M3 ACCEPTED); the command is a Success whose steps show it; four #38")
  void unavailableFirstMemberDoesNotStopTheOthers() {
    h.identity.failing("disableUserAccount", m1, down());

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));

    assertThat(h.calls.sequence())
        .containsExactly(
            "employers.ban",
            "employers.memberAccounts",
            "identity.disableUserAccount",
            "identity.disableUserAccount",
            "identity.disableUserAccount");
    assertThat(callTargets("identity.disableUserAccount")).containsExactly(m1, m2, m3);
    assertThat(h.identity.isDisabled(m1)).isFalse();
    assertThat(h.identity.isDisabled(m2)).isTrue();
    assertThat(h.identity.isDisabled(m3)).isTrue();
    assertThat(h.audit.all()).hasSize(4);
    AdminAuditEntry ban = h.audit.byAction(AdminAction.BAN_EMPLOYER).get(0);
    assertEntry(
        h,
        ban,
        h.admin,
        AdminAction.BAN_EMPLOYER,
        AuditTargetType.EMPLOYER,
        employer.value().toString(),
        ActionOutcome.ACCEPTED);
    assertRejectedMember(
        result,
        AdminAction.DISABLE_USER_ACCOUNT,
        m1,
        Codes.IAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE,
        1);
    assertAcceptedMember(result, AdminAction.DISABLE_USER_ACCOUNT, m2, 2);
    assertAcceptedMember(result, AdminAction.DISABLE_USER_ACCOUNT, m3, 3);
    assertThat(result.steps()).hasSize(4);
    assertThat(h.audit.all())
        .extracting(AdminAuditEntry::correlationId)
        .containsOnly(result.correlationId());
    List<AdminFollowUp> rows = h.followUps.forCorrelation(result.correlationId());
    assertThat(rows).hasSize(1);
    assertThat(h.followUps.all()).hasSize(1);
    AdminFollowUp followUp = rows.get(0);
    assertThat(followUp.targetUserAccountId()).isEqualTo(m1);
    assertThat(followUp.action()).isEqualTo(AdminAction.DISABLE_USER_ACCOUNT);
    assertThat(followUp.status()).isEqualTo(FollowUpStatus.PENDING);
    assertThat(followUp.reasonCode()).isEqualTo("BANNED");
    assertThat(followUp.adminId()).isEqualTo(admin);
    assertThat(followUp.nextAttemptAt()).isEqualTo(h.clock.instant().plus(FIVE_MINUTES));
    assertThat(h.recorded()).hasSize(4);
  }

  // ------------------------------------------------------------------ B1-02

  @Test
  @DisplayName(
      "T-BC14-B1-02 AC-BC14-07 INV-BC14-12 INV-BC14-14 BC-01 answers NOT_FOUND for M1: M2 and M3 are still disabled; M1's step is audited REJECTED with the code and reported; no follow-up is stored (a retry cannot fix it, A39)")
  void businessRejectionOfFirstMemberDoesNotStopTheOthersAndStoresNothing() {
    h.identity.failing("disableUserAccount", m1, missing());

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));

    assertThat(callTargets("identity.disableUserAccount")).containsExactly(m1, m2, m3);
    assertThat(h.identity.isDisabled(m2)).isTrue();
    assertThat(h.identity.isDisabled(m3)).isTrue();
    assertRejectedMember(
        result, AdminAction.DISABLE_USER_ACCOUNT, m1, Codes.IAM_NOT_FOUND, ErrorKind.NOT_FOUND, 1);
    assertAcceptedMember(result, AdminAction.DISABLE_USER_ACCOUNT, m2, 2);
    assertAcceptedMember(result, AdminAction.DISABLE_USER_ACCOUNT, m3, 3);
    assertThat(h.audit.all()).hasSize(4);
    assertThat(h.followUps.all()).isEmpty();
    assertThat(h.recorded()).hasSize(4);
  }

  @Test
  @DisplayName(
      "T-BC14-B1-03 INV-BC14-12 INV-BC14-14 a state rejection (INVALID_TRANSITION, e.g. an account that is not activated) of M2 in the middle: M3 is still disabled, M1 stays accepted, no follow-up")
  void invalidTransitionOfAMiddleMemberStoresNothing() {
    h.identity.failing(
        "disableUserAccount",
        m2,
        Error.invalidState("IDENTITY_ACCESS_INVALID_TRANSITION", "Not active."));

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));

    assertThat(callTargets("identity.disableUserAccount")).containsExactly(m1, m2, m3);
    assertThat(h.identity.isDisabled(m1)).isTrue();
    assertThat(h.identity.isDisabled(m3)).isTrue();
    assertRejectedMember(
        result,
        AdminAction.DISABLE_USER_ACCOUNT,
        m2,
        "IDENTITY_ACCESS_INVALID_TRANSITION",
        ErrorKind.INVALID_STATE,
        2);
    assertThat(result.steps()).hasSize(4);
    assertThat(h.followUps.all()).isEmpty();
  }

  // ------------------------------------------------------------------ B1-04

  @Test
  @DisplayName(
      "T-BC14-B1-04 AC-BC14-07 INV-BC14-14 BC-01 down for M1 and M3: M2 is accepted; two follow-ups, one per failed member (targets M1 and M3, none for M2), all of the one correlation id")
  void oneFollowUpPerUnavailableMember() {
    h.identity.failing("disableUserAccount", m1, down());
    h.identity.failing("disableUserAccount", m3, down());

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));

    assertThat(callTargets("identity.disableUserAccount")).containsExactly(m1, m2, m3);
    assertThat(h.identity.isDisabled(m2)).isTrue();
    assertRejectedMember(
        result,
        AdminAction.DISABLE_USER_ACCOUNT,
        m1,
        Codes.IAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE,
        1);
    assertAcceptedMember(result, AdminAction.DISABLE_USER_ACCOUNT, m2, 2);
    assertRejectedMember(
        result,
        AdminAction.DISABLE_USER_ACCOUNT,
        m3,
        Codes.IAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE,
        3);
    assertThat(h.followUps.all()).hasSize(2);
    assertThat(followUpTargets(result)).containsExactlyInAnyOrder(m1, m3);
    assertThat(h.followUps.forCorrelation(result.correlationId()))
        .allSatisfy(f -> {
          assertThat(f.status()).isEqualTo(FollowUpStatus.PENDING);
          assertThat(f.adminId()).isEqualTo(admin);
          assertThat(f.reasonCode()).isEqualTo("BANNED");
        });
  }

  @Test
  @DisplayName(
      "T-BC14-B1-05 AC-BC14-07 INV-BC14-14 a mix: M1 NOT_FOUND, M2 UNAVAILABLE, M3 accepted: only M2 gets a follow-up; M3 is disabled; the steps are REJECTED, REJECTED, ACCEPTED after the ban")
  void onlyTheUnavailableMemberOfAMixIsStored() {
    h.identity.failing("disableUserAccount", m1, missing());
    h.identity.failing("disableUserAccount", m2, down());

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));

    assertThat(result.steps())
        .extracting(s -> s.outcome())
        .containsExactly(
            ActionOutcome.ACCEPTED,
            ActionOutcome.REJECTED,
            ActionOutcome.REJECTED,
            ActionOutcome.ACCEPTED);
    assertThat(h.identity.isDisabled(m3)).isTrue();
    assertThat(h.followUps.all()).hasSize(1);
    assertThat(followUpTargets(result)).containsExactly(m2);
  }

  // ------------------------------------------------------------------ B1-06

  @Test
  @DisplayName(
      "T-BC14-B1-06 AC-BC14-07 AC-BC14-30 INV-BC14-14 BC-01 is down for every member: all three are tried and audited REJECTED, three follow-ups exist (one per member), the ban itself stays ACCEPTED (the owner change is not undone), the command is a Success")
  void identityDownForAllMembers() {
    h.identity.failing("disableUserAccount", down());

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));

    assertThat(callTargets("identity.disableUserAccount")).containsExactly(m1, m2, m3);
    assertThat(h.audit.all()).hasSize(4);
    assertThat(h.audit.byAction(AdminAction.BAN_EMPLOYER).get(0).outcome())
        .isEqualTo(ActionOutcome.ACCEPTED);
    assertRejectedMember(
        result,
        AdminAction.DISABLE_USER_ACCOUNT,
        m1,
        Codes.IAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE,
        1);
    assertRejectedMember(
        result,
        AdminAction.DISABLE_USER_ACCOUNT,
        m2,
        Codes.IAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE,
        2);
    assertRejectedMember(
        result,
        AdminAction.DISABLE_USER_ACCOUNT,
        m3,
        Codes.IAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE,
        3);
    assertThat(h.followUps.all()).hasSize(3);
    assertThat(followUpTargets(result)).containsExactlyInAnyOrder(m1, m2, m3);
    assertThat(h.calls.count("employers.ban")).isOne();
    assertThat(h.recorded()).hasSize(4);
  }

  // ------------------------------------------------------------------ B1-07

  @Test
  @DisplayName(
      "T-BC14-B1-07 AC-BC14-06 AC-BC14-07 DeactivateEmployer(E), BC-01 down for M1: M2 and M3 are disabled with the code \"DEACTIVATED_BY_ADMIN\"; the one follow-up (M1) carries that code")
  void deactivateEmployerContinuesAfterAnUnavailableMember() {
    h.identity.failing("disableUserAccount", m1, down());

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new DeactivateEmployer(employer, "closed down", h.admin)));

    assertThat(callTargets("identity.disableUserAccount")).containsExactly(m1, m2, m3);
    assertThat(h.calls.of("identity.disableUserAccount"))
        .allMatch(c -> c.args().get(2).equals("DEACTIVATED_BY_ADMIN"));
    assertThat(h.identity.isDisabled(m2)).isTrue();
    assertThat(h.identity.isDisabled(m3)).isTrue();
    assertThat(h.audit.byAction(AdminAction.DEACTIVATE_EMPLOYER)).hasSize(1);
    assertThat(result.steps()).hasSize(4);
    assertThat(h.followUps.all()).hasSize(1);
    AdminFollowUp followUp = h.followUps.forCorrelation(result.correlationId()).get(0);
    assertThat(followUp.targetUserAccountId()).isEqualTo(m1);
    assertThat(followUp.reasonCode()).isEqualTo("DEACTIVATED_BY_ADMIN");
  }

  // ------------------------------------------------------------------ B1-08

  @Test
  @DisplayName(
      "T-BC14-B1-08 AC-BC14-07 INV-BC14-14 ReinstateEmployer(E) (enable path), BC-01 down for M2: M1 and M3 are enabled, M2's step is REJECTED, one ENABLE_USER_ACCOUNT follow-up (M2) without a reason code")
  void reinstateContinuesAfterAnUnavailableMember() {
    h.identity.failing("enableUserAccount", m2, down());

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new ReinstateEmployer(employer, h.admin)));

    assertThat(h.calls.sequence())
        .containsExactly(
            "employers.reinstate",
            "employers.memberAccounts",
            "identity.enableUserAccount",
            "identity.enableUserAccount",
            "identity.enableUserAccount");
    assertThat(callTargets("identity.enableUserAccount")).containsExactly(m1, m2, m3);
    assertAcceptedMember(result, AdminAction.ENABLE_USER_ACCOUNT, m1, 1);
    assertRejectedMember(
        result,
        AdminAction.ENABLE_USER_ACCOUNT,
        m2,
        Codes.IAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE,
        2);
    assertAcceptedMember(result, AdminAction.ENABLE_USER_ACCOUNT, m3, 3);
    assertThat(h.audit.byAction(AdminAction.REINSTATE_EMPLOYER).get(0).outcome())
        .isEqualTo(ActionOutcome.ACCEPTED);
    assertThat(h.followUps.all()).hasSize(1);
    AdminFollowUp followUp = h.followUps.forCorrelation(result.correlationId()).get(0);
    assertThat(followUp.action()).isEqualTo(AdminAction.ENABLE_USER_ACCOUNT);
    assertThat(followUp.targetUserAccountId()).isEqualTo(m2);
    assertThat(followUp.reasonCode()).isNull();
    assertThat(followUp.adminId()).isEqualTo(admin);
  }

  @Test
  @DisplayName(
      "T-BC14-B1-09 INV-BC14-12 INV-BC14-14 reinstate, a NOT_FOUND of M1's enable: M2 and M3 are still enabled and no follow-up is stored")
  void reinstateBusinessRejectionOfFirstMemberStoresNothing() {
    h.identity.failing("enableUserAccount", m1, missing());

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new ReinstateEmployer(employer, h.admin)));

    assertThat(callTargets("identity.enableUserAccount")).containsExactly(m1, m2, m3);
    assertRejectedMember(
        result, AdminAction.ENABLE_USER_ACCOUNT, m1, Codes.IAM_NOT_FOUND, ErrorKind.NOT_FOUND, 1);
    assertAcceptedMember(result, AdminAction.ENABLE_USER_ACCOUNT, m2, 2);
    assertAcceptedMember(result, AdminAction.ENABLE_USER_ACCOUNT, m3, 3);
    assertThat(h.followUps.all()).isEmpty();
  }

  // ------------------------------------------------------------------ B1-10

  @Test
  @DisplayName(
      "T-BC14-B1-10 AC-BC14-30 INV-BC14-14 later retry of the follow-ups of M1 and M3 after BC-01 recovers: the existing retrier disables both with the original admin and reason code \"BANNED\"; both follow-ups are DONE; one ACCEPTED entry per member with the original correlation id; M2 is not called again")
  void retryOfIndependentFollowUps() {
    h.identity.failing("disableUserAccount", m1, down());
    h.identity.failing("disableUserAccount", m3, down());
    CompositeAdminActionResult banned =
        assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));
    assertThat(h.followUps.all()).hasSize(2);
    h.clock.advance(FIVE_MINUTES);
    h.identity.heal();
    h.events.clear();
    int callsBefore = h.calls.count("identity.disableUserAccount");

    h.retrier.run();

    assertThat(h.calls.count("identity.disableUserAccount")).isEqualTo(callsBefore + 2);
    List<CallLog.Call> retries =
        h.calls.of("identity.disableUserAccount").subList(callsBefore, callsBefore + 2);
    assertThat(retries)
        .extracting(c -> c.arg(0))
        .containsExactlyInAnyOrder((Object) m1, (Object) m3);
    assertThat(retries).allMatch(c -> c.args().get(1).equals(admin));
    assertThat(retries).allMatch(c -> c.args().get(2).equals("BANNED"));
    assertThat(h.followUps.all()).hasSize(2).allMatch(f -> f.status() == FollowUpStatus.DONE);
    assertThat(h.identity.isDisabled(m1)).isTrue();
    assertThat(h.identity.isDisabled(m3)).isTrue();
    for (UserAccountId user : List.of(m1, m3)) {
      List<AdminAuditEntry> accepted =
          h.audit.byAction(AdminAction.DISABLE_USER_ACCOUNT).stream()
              .filter(e ->
                  e.targetId().equals(user.value().toString())
                      && e.outcome() == ActionOutcome.ACCEPTED)
              .toList();
      assertThat(accepted).hasSize(1);
      assertThat(accepted.get(0).adminId()).isEqualTo(admin);
      assertThat(accepted.get(0).correlationId()).isEqualTo(banned.correlationId());
    }
    assertThat(h.recorded()).hasSize(2);
  }

  // ------------------------------------------------------------------ B1-11

  @Test
  @DisplayName(
      "T-BC14-B1-11 AC-BC14-07 INV-BC14-12 A31 stays: the owner step stops the employer chain whatever its error kind: BC-05 deactivate UNAVAILABLE and reinstate INVALID_TRANSITION each give one REJECTED entry, no member lookup, no BC-01 call, no follow-up")
  void ownerStepStillStopsTheEmployerChains() {
    h.employers.failing(
        "deactivate", employer, Error.unavailable("EMPLOYER_UNAVAILABLE", "Employer down."));
    h.employers.failing(
        "reinstate",
        employer,
        Error.invalidState(Codes.EMPLOYER_INVALID_TRANSITION, "Not deactivated."));

    CompositeAdminActionResult deactivated =
        assertSuccess(h.bus.send(new DeactivateEmployer(employer, "closed", h.admin)));
    CompositeAdminActionResult reinstated =
        assertSuccess(h.bus.send(new ReinstateEmployer(employer, h.admin)));

    assertThat(deactivated.steps()).hasSize(1);
    assertThat(reinstated.steps()).hasSize(1);
    assertThat(h.audit.all()).hasSize(2).allMatch(e -> e.outcome() == ActionOutcome.REJECTED);
    assertThat(h.calls.count("employers.memberAccounts")).isZero();
    assertThat(h.calls.count("identity.disableUserAccount")).isZero();
    assertThat(h.calls.count("identity.enableUserAccount")).isZero();
    assertThat(h.followUps.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-B1-12 AC-BC14-07 INV-BC14-12 the other chains keep their stop rule: a rejected BC-04 deactivate and a rejected BC-04 reactivate call no BC-01 step; a rejected BC-07 suspension of a REMOVE never calls remove")
  void otherChainsStillStopAfterARejectedOwnerStep() {
    JobSeekerId seeker = h.newSeeker();
    h.jobSeekers.failing(
        "deactivate", seeker, Error.invalidState("JOB_SEEKER_ALREADY_DEACTIVATED", "Already."));
    h.jobSeekers.failing(
        "reactivate", seeker, Error.invalidState("JOB_SEEKER_PROFILE_INVALID_TRANSITION", "Not."));
    JobPostingId job = h.newJob();
    h.jobPostings.posting(job, "ACTIVE");
    h.jobPostings.failing(
        "suspend", job, Error.invalidState(Codes.JOB_INVALID_TRANSITION, "Cannot suspend."));

    assertSuccess(h.bus.send(new DeactivateJobSeeker(seeker, "spam", h.admin)));
    assertSuccess(h.bus.send(new ReactivateJobSeeker(seeker, h.admin)));
    assertSuccess(
        h.bus.send(
            new ModerateJobPosting(
                job,
                ModerationDecision.REMOVE,
                ModerationReasonCode.MISLEADING_OR_FRAUDULENT,
                "illegal",
                h.admin)));

    assertThat(h.calls.count("identity.disableUserAccount")).isZero();
    assertThat(h.calls.count("identity.enableUserAccount")).isZero();
    assertThat(h.calls.count("jobPostings.remove")).isZero();
    assertThat(h.audit.all()).hasSize(3).allMatch(e -> e.outcome() == ActionOutcome.REJECTED);
    assertThat(h.followUps.all()).isEmpty();
  }
}
