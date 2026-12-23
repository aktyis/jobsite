package org.jobsite.backoffice.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertEntry;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertSteps;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.backoffice.acceptance.support.BackOfficeHarness;
import org.jobsite.backoffice.acceptance.support.Codes;
import org.jobsite.backoffice.application.command.BanEmployer;
import org.jobsite.backoffice.application.command.DeactivateEmployer;
import org.jobsite.backoffice.application.command.DeactivateJobSeeker;
import org.jobsite.backoffice.application.command.ReactivateJobSeeker;
import org.jobsite.backoffice.application.command.ReinstateEmployer;
import org.jobsite.backoffice.application.query.SearchEmployers;
import org.jobsite.backoffice.application.query.SearchJobSeekers;
import org.jobsite.backoffice.domain.model.AccountSummary;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S4: account administration and login disable / enable (US-52): T-BC14-A07, A08, A26, A30,
 * A31, A32, A38. The follow-up storage of a failed IAM step is slice S5 ({@link
 * FollowUpRetryAcceptanceTest}); these tests only assert what the admin sees.
 */
class AccountAdministrationAcceptanceTest {

  private BackOfficeHarness h;
  private JobSeekerId seeker;
  private EmployerId employer;
  private UserAccountId owner;
  private UserAccountId recruiter;
  private AdminId admin;

  @BeforeEach
  void setUp() {
    h = new BackOfficeHarness();
    seeker = h.newSeeker();
    employer = h.newEmployer();
    owner = h.newUser();
    recruiter = h.newUser();
    h.employers.members(employer, owner, recruiter);
    admin = BackOfficeHarness.adminOf(h.admin);
  }

  private UserAccountId accountOf(JobSeekerId s) {
    return new UserAccountId(s.value());
  }

  // ------------------------------------------------------------------ A07, A38

  @Test
  @DisplayName(
      "T-BC14-A07 AC-BC14-06 AC-BC14-07 DeactivateJobSeeker(S, \"spam\"): BC-04 deactivate(S, \"spam\", admin), then BC-01 disableUserAccount(UserAccountId(S), admin, \"DEACTIVATED_BY_ADMIN\"); two audit entries of one correlation id and two #38")
  void deactivateSeekerThenDisableLogin() {
    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new DeactivateJobSeeker(seeker, "spam", h.admin)));

    assertThat(h.calls.sequence())
        .containsExactly("jobSeekers.deactivate", "identity.disableUserAccount");
    assertThat(h.calls.of("jobSeekers.deactivate").get(0).args())
        .containsExactly(seeker, "spam", admin);
    assertThat(h.calls.of("identity.disableUserAccount").get(0).args())
        .containsExactly(accountOf(seeker), admin, "DEACTIVATED_BY_ADMIN");
    assertThat(h.audit.all()).hasSize(2);
    AdminAuditEntry deactivate = h.audit.byAction(AdminAction.DEACTIVATE_JOB_SEEKER).get(0);
    AdminAuditEntry disable = h.audit.byAction(AdminAction.DISABLE_USER_ACCOUNT).get(0);
    assertEntry(
        h,
        deactivate,
        h.admin,
        AdminAction.DEACTIVATE_JOB_SEEKER,
        AuditTargetType.JOB_SEEKER,
        seeker.value().toString(),
        ActionOutcome.ACCEPTED);
    assertEntry(
        h,
        disable,
        h.admin,
        AdminAction.DISABLE_USER_ACCOUNT,
        AuditTargetType.USER_ACCOUNT,
        seeker.value().toString(),
        ActionOutcome.ACCEPTED);
    assertThat(deactivate.reason()).isEqualTo("spam");
    assertThat(deactivate.correlationId()).isEqualTo(disable.correlationId());
    assertSteps(result, deactivate, disable);
    assertThat(h.recorded()).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC14-A07 AC-BC14-06 INV-BC14-07 deactivating a job seeker needs a reason: blank is BACK_OFFICE_REASON_REQUIRED, over 1000 characters BACK_OFFICE_REASON_TOO_LONG; neither BC-04 nor BC-01 is called")
  void deactivateSeekerNeedsAReason() {
    assertFailure(
        h.bus.send(new DeactivateJobSeeker(seeker, " ", h.admin)),
        Codes.REASON_REQUIRED,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.send(new DeactivateJobSeeker(seeker, "x".repeat(1001), h.admin)),
        Codes.REASON_TOO_LONG,
        ErrorKind.VALIDATION);

    assertThat(h.calls.size()).isZero();
    assertThat(h.audit.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A38 AC-BC14-06 AC-BC14-07 ReactivateJobSeeker(S): BC-04 reactivate(S, admin) then BC-01 enableUserAccount(UserAccountId(S), admin); two audit entries")
  void reactivateSeekerThenEnableLogin() {
    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new ReactivateJobSeeker(seeker, h.admin)));

    assertThat(h.calls.sequence())
        .containsExactly("jobSeekers.reactivate", "identity.enableUserAccount");
    assertThat(h.calls.of("jobSeekers.reactivate").get(0).args()).containsExactly(seeker, admin);
    assertThat(h.calls.of("identity.enableUserAccount").get(0).args())
        .containsExactly(accountOf(seeker), admin);
    AdminAuditEntry reactivate = h.audit.byAction(AdminAction.REACTIVATE_JOB_SEEKER).get(0);
    AdminAuditEntry enable = h.audit.byAction(AdminAction.ENABLE_USER_ACCOUNT).get(0);
    assertEntry(
        h,
        reactivate,
        h.admin,
        AdminAction.REACTIVATE_JOB_SEEKER,
        AuditTargetType.JOB_SEEKER,
        seeker.value().toString(),
        ActionOutcome.ACCEPTED);
    assertEntry(
        h,
        enable,
        h.admin,
        AdminAction.ENABLE_USER_ACCOUNT,
        AuditTargetType.USER_ACCOUNT,
        seeker.value().toString(),
        ActionOutcome.ACCEPTED);
    assertSteps(result, reactivate, enable);
    assertThat(h.audit.all()).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC14-A07 AC-BC14-07 INV-BC14-12 BC-04 rejects the deactivation: one REJECTED audit entry with its code, BC-01 is not called (an owner rejection triggers no IAM call)")
  void ownerRejectionTriggersNoIamCall() {
    h.jobSeekers.failing(
        "deactivate", seeker, Error.invalidState("JOB_SEEKER_ALREADY_DEACTIVATED", "Already."));

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new DeactivateJobSeeker(seeker, "spam", h.admin)));

    assertThat(h.calls.count("identity.disableUserAccount")).isZero();
    AdminAuditEntry entry = h.audit.only();
    assertThat(entry.action()).isEqualTo(AdminAction.DEACTIVATE_JOB_SEEKER);
    assertThat(entry.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo("JOB_SEEKER_ALREADY_DEACTIVATED");
    assertSteps(result, entry);
  }

  // ------------------------------------------------------------------ A08

  @Test
  @DisplayName(
      "T-BC14-A08 AC-BC14-06 AC-BC14-07 BanEmployer(E, \"fraud\") with members [O, R]: BC-05 ban, then BC-01 disable for O and for R with \"BANNED\" (in this order); three audit entries (BAN_EMPLOYER, DISABLE_USER_ACCOUNT x2) of one correlation id; three #38")
  void banDisablesEveryMember() {
    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));

    assertThat(h.calls.sequence())
        .containsExactly(
            "employers.ban",
            "employers.memberAccounts",
            "identity.disableUserAccount",
            "identity.disableUserAccount");
    assertThat(h.calls.of("employers.ban").get(0).args()).containsExactly(employer, admin, "fraud");
    List<org.jobsite.backoffice.acceptance.support.CallLog.Call> disables =
        h.calls.of("identity.disableUserAccount");
    assertThat(disables.get(0).args()).containsExactly(owner, admin, "BANNED");
    assertThat(disables.get(1).args()).containsExactly(recruiter, admin, "BANNED");
    assertThat(h.audit.all()).hasSize(3);
    AdminAuditEntry ban = h.audit.byAction(AdminAction.BAN_EMPLOYER).get(0);
    List<AdminAuditEntry> disabled = h.audit.byAction(AdminAction.DISABLE_USER_ACCOUNT);
    assertThat(disabled).hasSize(2);
    assertEntry(
        h,
        ban,
        h.admin,
        AdminAction.BAN_EMPLOYER,
        AuditTargetType.EMPLOYER,
        employer.value().toString(),
        ActionOutcome.ACCEPTED);
    assertThat(ban.reason()).isEqualTo("fraud");
    assertEntry(
        h,
        disabled.get(0),
        h.admin,
        AdminAction.DISABLE_USER_ACCOUNT,
        AuditTargetType.USER_ACCOUNT,
        owner.value().toString(),
        ActionOutcome.ACCEPTED);
    assertEntry(
        h,
        disabled.get(1),
        h.admin,
        AdminAction.DISABLE_USER_ACCOUNT,
        AuditTargetType.USER_ACCOUNT,
        recruiter.value().toString(),
        ActionOutcome.ACCEPTED);
    assertSteps(result, ban, disabled.get(0), disabled.get(1));
    assertThat(h.recorded()).hasSize(3);
    assertThat(h.identity.isDisabled(owner)).isTrue();
    assertThat(h.identity.isDisabled(recruiter)).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC14-A08 AC-BC14-06 DeactivateEmployer sends the reason code \"DEACTIVATED_BY_ADMIN\" (not the admin's text) to BC-01 for every member; the admin's reason goes to BC-05")
  void deactivateEmployerUsesTheDeactivationCode() {
    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new DeactivateEmployer(employer, "closed down", h.admin)));

    assertThat(h.calls.of("employers.deactivate").get(0).args())
        .containsExactly(employer, admin, "closed down");
    assertThat(h.calls.of("identity.disableUserAccount")).hasSize(2);
    assertThat(h.calls.of("identity.disableUserAccount"))
        .allMatch(c -> c.args().get(2).equals("DEACTIVATED_BY_ADMIN"));
    assertThat(result.steps()).hasSize(3);
    assertThat(h.audit.byAction(AdminAction.DEACTIVATE_EMPLOYER)).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC14-A08 INV-BC14-07 banning and deactivating an employer need a reason: blank is BACK_OFFICE_REASON_REQUIRED and no owner is called")
  void employerActionsNeedAReason() {
    assertFailure(
        h.bus.send(new BanEmployer(employer, "", h.admin)),
        Codes.REASON_REQUIRED,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.send(new DeactivateEmployer(employer, null, h.admin)),
        Codes.REASON_REQUIRED,
        ErrorKind.VALIDATION);

    assertThat(h.calls.size()).isZero();
    assertThat(h.audit.size()).isZero();
  }

  // ------------------------------------------------------------------ A30

  @Test
  @DisplayName(
      "T-BC14-A30 AC-BC14-06 AC-BC14-07 ReinstateEmployer(E) with members [O, R]: BC-05 reinstate, then BC-01 enable for O and R; three audit entries of one correlation id; no job posting is touched (postings are not resumed, G-EV-04)")
  void reinstateEnablesEveryMemberAndResumesNoPosting() {
    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new ReinstateEmployer(employer, h.admin)));

    assertThat(h.calls.sequence())
        .containsExactly(
            "employers.reinstate",
            "employers.memberAccounts",
            "identity.enableUserAccount",
            "identity.enableUserAccount");
    assertThat(h.calls.of("employers.reinstate").get(0).args()).containsExactly(employer, admin);
    assertThat(h.calls.of("identity.enableUserAccount").get(0).args())
        .containsExactly(owner, admin);
    assertThat(h.calls.of("identity.enableUserAccount").get(1).args())
        .containsExactly(recruiter, admin);
    assertThat(h.calls.sequence()).noneMatch(k -> k.startsWith("jobPostings."));
    assertThat(h.audit.all()).hasSize(3);
    AdminAuditEntry reinstate = h.audit.byAction(AdminAction.REINSTATE_EMPLOYER).get(0);
    List<AdminAuditEntry> enabled = h.audit.byAction(AdminAction.ENABLE_USER_ACCOUNT);
    assertThat(enabled).hasSize(2);
    assertSteps(result, reinstate, enabled.get(0), enabled.get(1));
  }

  // ------------------------------------------------------------------ A31

  @Test
  @DisplayName(
      "T-BC14-A31 AC-BC14-07 INV-BC14-12 BC-05 rejects the ban (EMPLOYER_INVALID_TRANSITION): exactly one REJECTED audit entry; the members are not even looked up and BC-01 is not called")
  void rejectedBanStopsTheChain() {
    h.employers.failing(
        "ban", employer, Error.invalidState(Codes.EMPLOYER_INVALID_TRANSITION, "Already banned."));

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));

    AdminAuditEntry entry = h.audit.only();
    assertThat(entry.action()).isEqualTo(AdminAction.BAN_EMPLOYER);
    assertThat(entry.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo(Codes.EMPLOYER_INVALID_TRANSITION);
    assertSteps(result, entry);
    assertThat(h.calls.count("employers.memberAccounts")).isZero();
    assertThat(h.calls.count("identity.disableUserAccount")).isZero();
    assertThat(h.recorded()).hasSize(1);
  }

  // ------------------------------------------------------------------ A32

  @Test
  @DisplayName(
      "T-BC14-A32 AC-BC14-07 the ban is accepted but BC-01 is down for R: O is disabled, R's step is audited REJECTED with IDENTITY_ACCESS_PROVIDER_UNAVAILABLE, the command is still a Success and its steps show R REJECTED; repeating it after recovery disables R and repeats O's idempotent disable successfully")
  void failedIamStepIsReportedAndRepeatable() {
    h.identity.failing(
        "disableUserAccount", recruiter, Error.unavailable(Codes.IAM_UNAVAILABLE, "IAM down."));

    CompositeAdminActionResult first =
        assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));

    assertThat(first.steps())
        .extracting(s -> s.outcome())
        .containsExactly(ActionOutcome.ACCEPTED, ActionOutcome.ACCEPTED, ActionOutcome.REJECTED);
    assertThat(first.steps().get(2).ownerErrorCode()).isEqualTo(Codes.IAM_UNAVAILABLE);
    assertThat(first.steps().get(2).ownerErrorKind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(h.identity.isDisabled(owner)).isTrue();
    assertThat(h.identity.isDisabled(recruiter)).isFalse();
    List<AdminAuditEntry> disabled = h.audit.byAction(AdminAction.DISABLE_USER_ACCOUNT);
    assertThat(disabled).hasSize(2);
    assertThat(disabled.get(0).outcome()).isEqualTo(ActionOutcome.ACCEPTED);
    assertThat(disabled.get(1).outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(disabled.get(1).ownerErrorCode()).isEqualTo(Codes.IAM_UNAVAILABLE);
    assertThat(disabled.get(1).targetId()).isEqualTo(recruiter.value().toString());
    int ownerDisablesBefore =
        (int)
            h.calls.of("identity.disableUserAccount").stream()
                .filter(c -> c.arg(0).equals(owner))
                .count();

    h.identity.heal();
    CompositeAdminActionResult retry =
        assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));

    assertThat(retry.steps()).extracting(s -> s.outcome()).containsOnly(ActionOutcome.ACCEPTED);
    assertThat(h.identity.isDisabled(recruiter)).isTrue();
    assertThat(h.identity.isDisabled(owner)).isTrue();
    long ownerDisablesAfter =
        h.calls.of("identity.disableUserAccount").stream()
            .filter(c -> c.arg(0).equals(owner))
            .count();
    assertThat(ownerDisablesAfter)
        .as("O was disabled again, idempotently")
        .isEqualTo(ownerDisablesBefore + 1L);
  }

  @Test
  @DisplayName(
      "T-BC14-A32 INV-BC14-12 a business rejection of a member's disable (account not found) stops nothing already done: it is audited REJECTED and reported")
  void businessRejectionOfAMemberIsReported() {
    h.identity.failing(
        "disableUserAccount", owner, Error.notFound(Codes.IAM_NOT_FOUND, "No such account."));

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new BanEmployer(employer, "fraud", h.admin)));

    assertThat(result.steps().get(1).outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(result.steps().get(1).ownerErrorCode()).isEqualTo(Codes.IAM_NOT_FOUND);
    assertThat(h.audit.byAction(AdminAction.BAN_EMPLOYER).get(0).outcome())
        .isEqualTo(ActionOutcome.ACCEPTED);
  }

  // ------------------------------------------------------------------ A26

  private AccountSummary seeker(String name, String status) {
    return new AccountSummary(
        UUID.randomUUID(), name, status, null, 0, Instant.parse("2026-11-01T08:00:00Z"));
  }

  private AccountSummary employerAccount(
      String name, String status, String verification, int members) {
    return new AccountSummary(
        UUID.randomUUID(),
        name,
        status,
        verification,
        members,
        Instant.parse("2026-11-02T08:00:00Z"));
  }

  @Test
  @DisplayName(
      "T-BC14-A26 AC-BC14-05 SearchJobSeekers(ACTIVE): of three seekers (two ACTIVE) the two ACTIVE ones come back with their account status; BC-04 got the status filter; reading audits nothing")
  void searchJobSeekers() {
    AccountSummary a = seeker("Amal", "ACTIVE");
    AccountSummary b = seeker("Bashir", "DEACTIVATED");
    AccountSummary c = seeker("Chadi", "ACTIVE");
    h.jobSeekers.account(a);
    h.jobSeekers.account(b);
    h.jobSeekers.account(c);

    Page<AccountSummary> page =
        assertSuccess(h.bus.ask(new SearchJobSeekers("ACTIVE", 0, 20, h.admin)));

    assertThat(page.items()).containsExactly(a, c);
    assertThat(page.items()).allMatch(s -> s.status().equals("ACTIVE"));
    assertThat(page.totalItems()).isEqualTo(2);
    assertThat(h.calls.of("jobSeekers.searchJobSeekers").get(0).args())
        .containsExactly("ACTIVE", 0, 20);
    assertThat(h.audit.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A26 AC-BC14-05 SearchEmployers(null): both employers come back with status, verification status and member count")
  void searchEmployers() {
    AccountSummary a = employerAccount("Acme", "ACTIVE", "VERIFIED", 3);
    AccountSummary b = employerAccount("Beta", "BANNED", "REJECTED", 1);
    h.employers.account(a);
    h.employers.account(b);

    Page<AccountSummary> page = assertSuccess(h.bus.ask(new SearchEmployers(null, 0, 20, h.admin)));

    assertThat(page.items()).containsExactly(a, b);
    assertThat(page.items().get(0).verificationStatus()).isEqualTo("VERIFIED");
    assertThat(page.items().get(0).memberCount()).isEqualTo(3);
    assertThat(h.calls.of("employers.searchEmployers").get(0).args()).containsExactly(null, 0, 20);
  }

  @Test
  @DisplayName(
      "T-BC14-A26 AC-BC14-05 a reader outage is BACK_OFFICE_UPSTREAM_UNAVAILABLE (UNAVAILABLE) for both searches")
  void searchOutage() {
    h.jobSeekers.failing(
        "searchJobSeekers", Error.unavailable(Codes.UPSTREAM_UNAVAILABLE, "Down."));
    h.employers.failing("searchEmployers", Error.unavailable(Codes.UPSTREAM_UNAVAILABLE, "Down."));

    assertFailure(
        h.bus.ask(new SearchJobSeekers("ACTIVE", 0, 20, h.admin)),
        Codes.UPSTREAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);
    assertFailure(
        h.bus.ask(new SearchEmployers(null, 0, 20, h.admin)),
        Codes.UPSTREAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);
  }

  @Test
  @DisplayName(
      "T-BC14-A26 G4 CX-05 both searches validate the paging before calling the reader: page -1, size 0 and size 101 are BACK_OFFICE_INVALID_PAGE; size 100 is accepted")
  void searchPagingIsValidated() {
    Result<Page<AccountSummary>> a = h.bus.ask(new SearchEmployers(null, -1, 20, h.admin));
    Result<Page<AccountSummary>> b = h.bus.ask(new SearchEmployers(null, 0, 0, h.admin));
    Result<Page<AccountSummary>> c = h.bus.ask(new SearchEmployers(null, 0, 101, h.admin));
    Result<Page<AccountSummary>> d = h.bus.ask(new SearchJobSeekers(null, 0, 101, h.admin));

    assertFailure(a, Codes.INVALID_PAGE, ErrorKind.VALIDATION);
    assertFailure(b, Codes.INVALID_PAGE, ErrorKind.VALIDATION);
    assertFailure(c, Codes.INVALID_PAGE, ErrorKind.VALIDATION);
    assertFailure(d, Codes.INVALID_PAGE, ErrorKind.VALIDATION);
    assertThat(h.calls.size()).as("the readers were not called").isZero();

    assertSuccess(h.bus.ask(new SearchEmployers(null, 0, 100, h.admin)));
    assertSuccess(h.bus.ask(new SearchJobSeekers(null, 0, 100, h.admin)));
  }
}
