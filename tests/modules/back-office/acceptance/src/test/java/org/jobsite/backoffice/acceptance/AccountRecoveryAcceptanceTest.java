package org.jobsite.backoffice.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertEntry;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertSteps;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jobsite.backoffice.acceptance.support.BackOfficeHarness;
import org.jobsite.backoffice.acceptance.support.Codes;
import org.jobsite.backoffice.acceptance.support.LogCapture;
import org.jobsite.backoffice.application.command.TriggerPasswordReset;
import org.jobsite.backoffice.application.command.UnlockAccount;
import org.jobsite.backoffice.application.query.AuditEntryView;
import org.jobsite.backoffice.application.query.GetAccessHistory;
import org.jobsite.backoffice.application.query.SearchAuditEntries;
import org.jobsite.backoffice.domain.model.AccessHistoryItem;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AdminAuditEntryId;
import org.jobsite.backoffice.domain.model.AuditFilter;
import org.jobsite.backoffice.domain.model.AuditSource;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S1: account recovery (US-53) and the admin audit log (US-54): T-BC14-A09, A10, A17 and the
 * planner-added A46 (= T-SAGA-ModerationAction-07).
 */
class AccountRecoveryAcceptanceTest {

  private static final String AUDIT_PENDING = "AUDIT_PENDING";

  /** Package section 7: {@code AUDIT_PENDING action=... target=... correlationId=...}. */
  private static final Pattern CORRELATION =
      Pattern.compile(
          "correlationId=([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})");

  private BackOfficeHarness h;
  private UserAccountId target;

  @BeforeEach
  void setUp() {
    h = new BackOfficeHarness();
    target = h.newUser();
  }

  // ------------------------------------------------------------------ A09

  @Test
  @DisplayName(
      "T-BC14-A09 AC-BC14-08 AC-BC14-10 AC-BC14-11 TriggerPasswordReset: BC-01 is called with the target and the admin id; one audit entry (admin, action, target, time, outcome, correlation id) and one #38 without a reason")
  void passwordResetIsRoutedAndAudited() {
    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new TriggerPasswordReset(target, h.admin)));

    assertThat(h.calls.of("identity.triggerPasswordReset")).hasSize(1);
    assertThat(h.calls.of("identity.triggerPasswordReset").get(0).args())
        .containsExactly(target, BackOfficeHarness.adminOf(h.admin));
    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.admin,
        AdminAction.TRIGGER_PASSWORD_RESET,
        AuditTargetType.USER_ACCOUNT,
        target.value().toString(),
        ActionOutcome.ACCEPTED);
    assertSteps(result, entry);
    assertThat(h.recorded()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC14-A09 AC-BC14-08 AC-BC14-10 UnlockAccount: BC-01 unlockAccount is called with the target and the admin id; audited as UNLOCK_ACCOUNT")
  void unlockIsRoutedAndAudited() {
    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new UnlockAccount(target, h.admin)));

    assertThat(h.calls.of("identity.unlockAccount").get(0).args())
        .containsExactly(target, BackOfficeHarness.adminOf(h.admin));
    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.admin,
        AdminAction.UNLOCK_ACCOUNT,
        AuditTargetType.USER_ACCOUNT,
        target.value().toString(),
        ActionOutcome.ACCEPTED);
    assertSteps(result, entry);
    assertThat(h.recorded()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC14-A09 AC-BC14-10 AC-BC14-11 an owner rejection is still audited: BC-01 answers IDENTITY_ACCESS_ACCOUNT_NOT_FOUND, the command is a Success whose step is REJECTED with that code and kind, the entry is stored REJECTED with the code and #38 says REJECTED")
  void ownerRejectionIsAudited() {
    h.identity.failing(
        "unlockAccount", target, Error.notFound(Codes.IAM_NOT_FOUND, "No such account."));

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new UnlockAccount(target, h.admin)));

    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.admin,
        AdminAction.UNLOCK_ACCOUNT,
        AuditTargetType.USER_ACCOUNT,
        target.value().toString(),
        ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo(Codes.IAM_NOT_FOUND);
    assertSteps(result, entry);
    assertThat(result.steps().get(0).ownerErrorKind()).isEqualTo(ErrorKind.NOT_FOUND);
    assertThat(result.steps().get(0).value()).as("no value of a rejected step").isNull();
  }

  @Test
  @DisplayName(
      "T-BC14-A09 AC-BC14-11 INV-BC14-01 an UNAVAILABLE owner answer is audited REJECTED with the owner's code, never swallowed")
  void unavailableOwnerIsAuditedRejected() {
    h.identity.failing("triggerPasswordReset", Error.unavailable(Codes.IAM_UNAVAILABLE, "Down."));

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new TriggerPasswordReset(target, h.admin)));

    AdminAuditEntry entry = h.audit.only();
    assertThat(entry.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo(Codes.IAM_UNAVAILABLE);
    assertThat(result.steps().get(0).ownerErrorKind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(h.recordedFor(entry).outcome()).isEqualTo("REJECTED");
  }

  @Test
  @DisplayName(
      "T-BC14-A09 INV-BC14-01 two recoveries are two entries with two different correlation ids")
  void everyActionHasItsOwnCorrelationId() {
    CompositeAdminActionResult first =
        assertSuccess(h.bus.send(new UnlockAccount(target, h.admin)));
    CompositeAdminActionResult second =
        assertSuccess(h.bus.send(new UnlockAccount(target, h.admin)));

    assertThat(h.audit.all()).hasSize(2);
    assertThat(first.correlationId()).isNotEqualTo(second.correlationId());
  }

  // ------------------------------------------------------------------ A10

  @Test
  @DisplayName(
      "T-BC14-A10 AC-BC14-09 GetAccessHistory returns the BC-01 list as it is, for the target and the requested limit; reading history writes no audit entry and publishes nothing")
  void accessHistoryIsPassedThrough() {
    List<AccessHistoryItem> items =
        List.of(
            new AccessHistoryItem(UUID.randomUUID(), h.clock.instant(), "LOGIN", "SUCCESS", null),
            new AccessHistoryItem(
                UUID.randomUUID(),
                h.clock.instant().minusSeconds(60),
                "LOGIN",
                "FAILURE",
                "BAD_PASSWORD"),
            new AccessHistoryItem(
                UUID.randomUUID(),
                h.clock.instant().minusSeconds(120),
                "LOCKOUT",
                "SUCCESS",
                null));
    h.identity.history(items);

    List<AccessHistoryItem> result =
        assertSuccess(h.bus.ask(new GetAccessHistory(target, 100, h.admin)));

    assertThat(result).isEqualTo(items);
    assertThat(h.calls.of("identity.recentAccessHistory").get(0).args())
        .containsExactly(target, 100);
    assertThat(h.audit.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A10 AC-BC14-09 the limit is 1..100: 0 and 101 are a validation error before BC-01 is called; 1 and 100 are accepted")
  void accessHistoryLimitIsValidated() {
    Result<List<AccessHistoryItem>> zero = h.bus.ask(new GetAccessHistory(target, 0, h.admin));
    Result<List<AccessHistoryItem>> tooMany = h.bus.ask(new GetAccessHistory(target, 101, h.admin));

    assertThat(zero.isFailure()).isTrue();
    assertThat(zero.error().kind()).isEqualTo(ErrorKind.VALIDATION);
    assertThat(tooMany.isFailure()).isTrue();
    assertThat(tooMany.error().kind()).isEqualTo(ErrorKind.VALIDATION);
    assertThat(h.calls.count("identity.recentAccessHistory")).isZero();

    assertSuccess(h.bus.ask(new GetAccessHistory(target, 1, h.admin)));
    assertSuccess(h.bus.ask(new GetAccessHistory(target, 100, h.admin)));
    assertThat(h.calls.count("identity.recentAccessHistory")).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC14-A10 G4 a BC-01 outage on the history read is BACK_OFFICE_UPSTREAM_UNAVAILABLE (UNAVAILABLE)")
  void accessHistoryOutage() {
    h.identity.failing(
        "recentAccessHistory", Error.unavailable(Codes.UPSTREAM_UNAVAILABLE, "Down."));

    Result<List<AccessHistoryItem>> result = h.bus.ask(new GetAccessHistory(target, 10, h.admin));

    assertFailure(result, Codes.UPSTREAM_UNAVAILABLE, ErrorKind.UNAVAILABLE);
  }

  // ------------------------------------------------------------------ A17

  private AdminAuditEntry seedEntry(
      AdminId admin, AdminAction action, AuditTargetType type, String targetId, Instant at) {
    AdminAuditEntry e =
        AdminAuditEntry.record(
            new AdminAuditEntryId(UUID.randomUUID()),
            admin,
            action,
            type,
            targetId,
            null,
            null,
            null,
            ActionOutcome.ACCEPTED,
            null,
            AuditSource.ADMIN_COMMAND,
            UUID.randomUUID(),
            at);
    h.audit.save(e);
    return e;
  }

  @Test
  @DisplayName(
      "T-BC14-A17 AC-BC14-13 SearchAuditEntries: 5 entries of 2 admins, 3 actions and 5 dates; by admin, by action, by target and by date range return the exact subsets, newest first; with no filter all five, newest first")
  void auditSearchFilters() {
    AdminId a1 = new AdminId(UUID.randomUUID());
    AdminId a2 = new AdminId(UUID.randomUUID());
    Instant d1 = BackOfficeHarness.T0.minus(Duration.ofDays(4));
    Instant d2 = BackOfficeHarness.T0.minus(Duration.ofDays(3));
    Instant d3 = BackOfficeHarness.T0.minus(Duration.ofDays(2));
    Instant d4 = BackOfficeHarness.T0.minus(Duration.ofDays(1));
    Instant d5 = BackOfficeHarness.T0;
    AdminAuditEntry e1 =
        seedEntry(a1, AdminAction.UNLOCK_ACCOUNT, AuditTargetType.USER_ACCOUNT, "u-1", d1);
    AdminAuditEntry e2 =
        seedEntry(a2, AdminAction.UNLOCK_ACCOUNT, AuditTargetType.USER_ACCOUNT, "u-2", d2);
    AdminAuditEntry e3 =
        seedEntry(a1, AdminAction.TRIGGER_PASSWORD_RESET, AuditTargetType.USER_ACCOUNT, "u-1", d3);
    AdminAuditEntry e4 =
        seedEntry(a2, AdminAction.APPROVE_PARTNER, AuditTargetType.PARTNER, "p-1", d4);
    AdminAuditEntry e5 =
        seedEntry(a1, AdminAction.APPROVE_PARTNER, AuditTargetType.PARTNER, "p-2", d5);

    assertThat(ids(search(new AuditFilter(null, null, null, null, null, null))))
        .containsExactly(e5.id(), e4.id(), e3.id(), e2.id(), e1.id());
    assertThat(ids(search(new AuditFilter(a1, null, null, null, null, null))))
        .containsExactly(e5.id(), e3.id(), e1.id());
    assertThat(
            ids(search(new AuditFilter(null, AdminAction.UNLOCK_ACCOUNT, null, null, null, null))))
        .containsExactly(e2.id(), e1.id());
    assertThat(
            ids(
                search(
                    new AuditFilter(null, null, AuditTargetType.USER_ACCOUNT, "u-1", null, null))))
        .containsExactly(e3.id(), e1.id());
    assertThat(
            ids(
                search(
                    new AuditFilter(
                        null, null, null, null, d2.minusSeconds(1), d4.plusSeconds(1)))))
        .containsExactly(e4.id(), e3.id(), e2.id());
    assertThat(ids(search(new AuditFilter(a2, AdminAction.APPROVE_PARTNER, null, null, d3, d5))))
        .containsExactly(e4.id());
  }

  @Test
  @DisplayName(
      "T-BC14-A17 AC-BC14-13 the audit view reports every field of an entry (admin, action, target, reason, before, after, outcome, owner code, source, correlation id, time); reading writes nothing")
  void auditViewCarriesTheEntry() {
    AdminAuditEntry stored =
        AdminAuditEntry.record(
            new AdminAuditEntryId(UUID.randomUUID()),
            BackOfficeHarness.adminOf(h.admin),
            AdminAction.UPDATE_SYSTEM_SETTING,
            AuditTargetType.SYSTEM_SETTING,
            "identity-access.session-timeout-minutes",
            "seasonal",
            "30",
            "45",
            ActionOutcome.REJECTED,
            "SOME_OWNER_CODE",
            AuditSource.OWNER_EVENT,
            UUID.randomUUID(),
            h.clock.instant());
    h.audit.save(stored);

    AuditEntryView view =
        search(new AuditFilter(null, null, null, null, null, null)).items().get(0);

    assertThat(view.id()).isEqualTo(stored.id().value());
    assertThat(view.adminId()).isEqualTo(stored.adminId());
    assertThat(view.action()).isEqualTo("UPDATE_SYSTEM_SETTING");
    assertThat(view.targetType()).isEqualTo("SYSTEM_SETTING");
    assertThat(view.targetId()).isEqualTo("identity-access.session-timeout-minutes");
    assertThat(view.reason()).isEqualTo("seasonal");
    assertThat(view.before()).isEqualTo("30");
    assertThat(view.after()).isEqualTo("45");
    assertThat(view.outcome()).isEqualTo("REJECTED");
    assertThat(view.ownerErrorCode()).isEqualTo("SOME_OWNER_CODE");
    assertThat(view.source()).isEqualTo("OWNER_EVENT");
    assertThat(view.correlationId()).isEqualTo(stored.correlationId());
    assertThat(view.at()).isEqualTo(stored.at());
    assertThat(h.audit.size()).isOne();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A17 AC-BC14-13 from after to is BACK_OFFICE_INVALID_DATE_RANGE (VALIDATION); from equal to is a valid single-instant range")
  void auditSearchDateRange() {
    Instant now = h.clock.instant();
    seedEntry(
        BackOfficeHarness.adminOf(h.admin),
        AdminAction.UNLOCK_ACCOUNT,
        AuditTargetType.USER_ACCOUNT,
        "u-1",
        now);

    Result<Page<AuditEntryView>> inverted =
        h.bus.ask(
            new SearchAuditEntries(
                new AuditFilter(null, null, null, null, now, now.minusSeconds(1)), 0, 20, h.admin));
    assertFailure(inverted, Codes.INVALID_DATE_RANGE, ErrorKind.VALIDATION);

    Result<Page<AuditEntryView>> single =
        h.bus.ask(
            new SearchAuditEntries(
                new AuditFilter(null, null, null, null, now, now), 0, 20, h.admin));
    assertThat(assertSuccess(single).items()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC14-A17 G4 paging is validated on every paged query: page -1, size 0 and size 101 are BACK_OFFICE_INVALID_PAGE (VALIDATION); size 1 and size 100 are accepted")
  void auditSearchPaging() {
    AuditFilter any = new AuditFilter(null, null, null, null, null, null);

    assertFailure(
        h.bus.ask(new SearchAuditEntries(any, -1, 20, h.admin)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.ask(new SearchAuditEntries(any, 0, 0, h.admin)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.ask(new SearchAuditEntries(any, 0, 101, h.admin)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);

    assertSuccess(h.bus.ask(new SearchAuditEntries(any, 0, 1, h.admin)));
    assertSuccess(h.bus.ask(new SearchAuditEntries(any, 0, 100, h.admin)));
  }

  @Test
  @DisplayName(
      "T-BC14-A17 AC-BC14-13 the page reports page, size and the total of the filtered set")
  void auditSearchPages() {
    AdminId a1 = new AdminId(UUID.randomUUID());
    for (int i = 0; i < 5; i++) {
      seedEntry(
          a1,
          AdminAction.UNLOCK_ACCOUNT,
          AuditTargetType.USER_ACCOUNT,
          "u-" + i,
          BackOfficeHarness.T0.minusSeconds(100L - i));
    }

    Page<AuditEntryView> second = search(new AuditFilter(a1, null, null, null, null, null), 1, 2);

    assertThat(second.items()).hasSize(2);
    assertThat(second.page()).isEqualTo(1);
    assertThat(second.size()).isEqualTo(2);
    assertThat(second.totalItems()).isEqualTo(5);
    assertThat(second.items().get(0).targetId()).isEqualTo("u-2");
    assertThat(second.items().get(1).targetId()).isEqualTo("u-1");
  }

  private Page<AuditEntryView> search(AuditFilter filter) {
    return search(filter, 0, 20);
  }

  private Page<AuditEntryView> search(AuditFilter filter, int page, int size) {
    return assertSuccess(h.bus.ask(new SearchAuditEntries(filter, page, size, h.admin)));
  }

  private static List<AdminAuditEntryId> ids(Page<AuditEntryView> page) {
    return page.items().stream().map(v -> new AdminAuditEntryId(v.id())).toList();
  }

  // ------------------------------------------------------------------ A46
  // (T-SAGA-ModerationAction-07)

  @Test
  @DisplayName(
      "T-BC14-A46 T-SAGA-ModerationAction-07 AC-BC14-28 the owner call succeeds, the audit write throws: the command fails with BACK_OFFICE_AUDIT_FAILED (UNAVAILABLE), the owner change is kept (BC-01 was called once and is not undone), no #38 is left, AUDIT_PENDING was logged before the owner call and an ERROR carries the same correlation id")
  void auditFailureAfterOwnerCommit() {
    h.audit.failOnSave(new IllegalStateException("db down (test)"));
    try (LogCapture log = new LogCapture()) {
      Result<CompositeAdminActionResult> result = h.bus.send(new UnlockAccount(target, h.admin));

      assertFailure(result, Codes.AUDIT_FAILED, ErrorKind.UNAVAILABLE);
      assertThat(h.calls.count("identity.unlockAccount")).as("the owner change is kept").isOne();
      assertThat(h.audit.size()).isZero();
      assertThat(h.events.events()).as("no #38 for an entry that was not written").isEmpty();

      List<LogCapture.Line> lines = log.lines();
      LogCapture.Line pending =
          lines.stream()
              .filter(l -> l.level().equals("INFO") && l.message().contains(AUDIT_PENDING))
              .findFirst()
              .orElseThrow(() -> new AssertionError("no INFO line with AUDIT_PENDING: " + lines));
      Matcher m = CORRELATION.matcher(pending.message());
      assertThat(m.find())
          .as("AUDIT_PENDING carries correlationId=<uuid>: " + pending.message())
          .isTrue();
      String correlationId = m.group(1);
      assertThat(
              lines.stream()
                  .filter(l -> l.level().equals("ERROR") && l.message().contains(correlationId))
                  .count())
          .as("an ERROR line with the correlation id %s in %s", correlationId, lines)
          .isGreaterThanOrEqualTo(1);
    }
  }

  @Test
  @DisplayName(
      "T-BC14-A46 AC-BC14-28 the audit failure is not sticky: with a healthy repository the same command is audited normally")
  void auditFailureIsNotSticky() {
    h.audit.failOnSave(new IllegalStateException("db down (test)"));
    assertThat(h.bus.send(new TriggerPasswordReset(target, h.admin)).isFailure()).isTrue();

    h.audit.heal();
    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new TriggerPasswordReset(target, h.admin)));

    assertThat(result.steps()).hasSize(1);
    assertThat(h.audit.only().outcome()).isEqualTo(ActionOutcome.ACCEPTED);
  }
}
