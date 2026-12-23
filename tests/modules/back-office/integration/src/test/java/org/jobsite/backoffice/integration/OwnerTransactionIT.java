package org.jobsite.backoffice.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jobsite.backoffice.application.command.ApproveEmployerVerification;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.integration.support.BackOfficeIntegrationTest;
import org.jobsite.backoffice.integration.support.FixtureOwnerModule;
import org.jobsite.backoffice.integration.support.FixtureOwnerModule.FixtureOwnerCommit;
import org.jobsite.backoffice.integration.support.LogCapture;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.contracts.api.VerificationOfficerCommands;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T-BC14-I10 (K-47, INV-BC14-04, G-XQ-20) with the real {@code TransactionalCommandBus}: the owner
 * call of an admin action is a nested send in the owner's own transaction. The fake owner interface
 * {@code VerificationOfficerCommands.approve} forwards to the test owner module {@link
 * FixtureOwnerModule}, whose handler inserts a row into its own schema and then returns a Failure
 * (variant 1) or a Success (variant 2).
 */
class OwnerTransactionIT extends BackOfficeIntegrationTest {

  private static final Pattern PENDING_LINE =
      Pattern.compile("AUDIT_PENDING.*correlationId=([0-9a-fA-F-]{36})");
  private static final Pattern CORRELATION = Pattern.compile("correlationId=([0-9a-fA-F-]{36})");

  private Actor officerActor(UUID account) {
    return TestActors.user(new UserAccountId(account), true, Role.VERIFICATION_OFFICER);
  }

  private void ownerForwardsTo(UUID item, boolean fail) {
    owners.on(
        VerificationOfficerCommands.class,
        "approve",
        a -> {
          Result<UUID> result = commands.send(new FixtureOwnerCommit(item, fail));
          return result.isSuccess() ? Result.success() : Result.failure(result.error());
        });
  }

  private boolean ownerRowExists(UUID item) {
    return count("SELECT count(*) FROM bo_fixture_owner.item WHERE id = ?", item) == 1;
  }

  @Test
  @DisplayName(
      "T-BC14-I10 variant 1 K-41 K-47 the owner commits a row and returns a Failure: the owner's row is absent (its own transaction rolled back), and BO's audit row (REJECTED, with the owner's code) and the outbox row of #38 are present; the command is a Success")
  void ownerFailureRollsBackOnlyTheOwner() {
    UUID item = UUID.randomUUID();
    UUID officer = UUID.randomUUID();
    EmployerId employer = new EmployerId(UUID.randomUUID());
    ownerForwardsTo(item, true);

    CompositeAdminActionResult result =
        assertSuccess(
            commands.send(new ApproveEmployerVerification(employer, officerActor(officer))));

    assertThat(ownerRowExists(item)).as("owner row").isFalse();
    assertThat(result.steps()).hasSize(1);
    assertThat(result.steps().get(0).outcome().name()).isEqualTo("REJECTED");
    assertThat(
            row(
                "SELECT outcome, owner_error_code, admin_id FROM back_office.admin_audit_entry WHERE target_id = ?",
                employer.value().toString()))
        .containsEntry("outcome", "REJECTED")
        .containsEntry("owner_error_code", FixtureOwnerModule.REJECTED_CODE)
        .containsEntry("admin_id", officer);
    assertThat(
            outboxCount(
                "ModerationActionRecorded",
                result.steps().get(0).auditEntryId().value().toString()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC14-I10 variant 2 G-XQ-20 BO's own transaction is forced to roll back after the owner committed (the outbox insert of #38 fails): the owner's row is present, BO's audit row is absent, no #38 exists, the answer is a Failure BACK_OFFICE_AUDIT_FAILED (UNAVAILABLE), and an ERROR line carries the same correlation id as the AUDIT_PENDING line logged before the owner call")
  void boRollbackKeepsTheOwnerChange() {
    UUID item = UUID.randomUUID();
    UUID officer = UUID.randomUUID();
    EmployerId employer = new EmployerId(UUID.randomUUID());
    ownerForwardsTo(item, false);
    Runnable undo = failOutboxInsert("ModerationActionRecorded", officer);
    Result<CompositeAdminActionResult> result;
    List<LogCapture.Line> lines;
    try (LogCapture log = new LogCapture()) {
      try {
        result = commands.send(new ApproveEmployerVerification(employer, officerActor(officer)));
      } finally {
        undo.run();
      }
      lines = log.lines();
    }

    assertThat(ownerRowExists(item))
        .as("owner row stays: the owner committed in its own transaction")
        .isTrue();
    assertThat(auditRowsOfTarget(employer.value().toString())).as("BO audit row").isZero();
    assertThat(result.isFailure()).isTrue();
    assertThat(result.error().code()).isEqualTo("BACK_OFFICE_AUDIT_FAILED");
    assertThat(result.error().kind().name()).isEqualTo("UNAVAILABLE");
    String pending =
        lines.stream()
            .filter(l -> l.message().contains("AUDIT_PENDING"))
            .map(LogCapture.Line::message)
            .findFirst()
            .orElseThrow();
    Matcher pendingMatcher = PENDING_LINE.matcher(pending);
    assertThat(pendingMatcher.find()).as(pending).isTrue();
    String correlation = pendingMatcher.group(1);
    List<LogCapture.Line> errors = lines.stream().filter(l -> l.level().equals("ERROR")).toList();
    assertThat(errors).hasSize(1);
    Matcher errorMatcher = CORRELATION.matcher(errors.get(0).message());
    assertThat(errorMatcher.find()).as(errors.get(0).message()).isTrue();
    assertThat(errorMatcher.group(1)).isEqualTo(correlation);
    assertThat(errors.get(0).message()).doesNotContain("reason");
  }
}
