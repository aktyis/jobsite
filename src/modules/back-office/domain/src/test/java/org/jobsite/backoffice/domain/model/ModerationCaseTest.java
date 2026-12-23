package org.jobsite.backoffice.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ModerationCaseTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

  private static Result<ModerationCase> decide(
      ModerationDecision decision, ModerationReasonCode code, String reason) {
    return ModerationCase.decide(
        new ModerationCaseId(UUID.randomUUID()),
        new JobPostingId(UUID.randomUUID()),
        decision,
        code,
        reason,
        new AdminId(UUID.randomUUID()),
        NOW);
  }

  private static AdminAuditEntryId entry() {
    return new AdminAuditEntryId(UUID.randomUUID());
  }

  @Test
  @DisplayName("T-BC14-U08 SUSPEND without a reason is BACK_OFFICE_REASON_REQUIRED")
  void reasonRequired() {
    assertThat(
            decide(ModerationDecision.SUSPEND, ModerationReasonCode.INAPPROPRIATE_CONTENT, "")
                .error()
                .code())
        .isEqualTo(BackOfficeErrors.REASON_REQUIRED);
  }

  @Test
  @DisplayName("SUSPEND and REMOVE need a reason code, REINSTATE drops it")
  void reasonCode() {
    assertThat(decide(ModerationDecision.SUSPEND, null, "r").error().code())
        .isEqualTo(BackOfficeErrors.REASON_CODE_REQUIRED);
    assertThat(decide(ModerationDecision.REMOVE, null, "r").error().code())
        .isEqualTo(BackOfficeErrors.REASON_CODE_REQUIRED);
    ModerationCase reinstate =
        decide(ModerationDecision.REINSTATE, ModerationReasonCode.INAPPROPRIATE_CONTENT, " back ")
            .value();
    assertThat(reinstate.reasonCode()).isNull();
    assertThat(reinstate.reason()).isEqualTo("back");
    assertThat(reinstate.decidedAt()).isEqualTo(NOW);
    assertThat(reinstate.outcome()).isNull();
  }

  @Test
  @DisplayName("T-BC14-U09 the outcome is recorded once")
  void outcomeOnce() {
    ModerationCase c =
        decide(ModerationDecision.SUSPEND, ModerationReasonCode.INAPPROPRIATE_CONTENT, "r").value();
    AdminAuditEntryId first = entry();

    c.recordOutcome(ActionOutcome.REJECTED, "OWNER", first);

    assertThat(c.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(c.ownerErrorCode()).isEqualTo("OWNER");
    assertThat(c.auditEntryId()).isEqualTo(first);
    assertThatThrownBy(() -> c.recordOutcome(ActionOutcome.ACCEPTED, null, entry()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("an accepted outcome carries no error code")
  void acceptedHasNoCode() {
    ModerationCase c = decide(ModerationDecision.REINSTATE, null, "r").value();

    c.recordOutcome(ActionOutcome.ACCEPTED, "IGNORED", entry());

    assertThat(c.ownerErrorCode()).isNull();
  }

  @Test
  @DisplayName(
      "T-BC14-U12 the suspend step of a REMOVE case is recorded once; other cases have none")
  void suspendStepOnce() {
    ModerationCase c =
        decide(ModerationDecision.REMOVE, ModerationReasonCode.INAPPROPRIATE_CONTENT, "r").value();
    AdminAuditEntryId step = entry();

    c.recordSuspendStep(step);

    assertThat(c.suspendAuditEntryId()).isEqualTo(step);
    assertThatThrownBy(() -> c.recordSuspendStep(entry()))
        .isInstanceOf(IllegalStateException.class);
    ModerationCase suspend =
        decide(ModerationDecision.SUSPEND, ModerationReasonCode.INAPPROPRIATE_CONTENT, "r").value();
    assertThatThrownBy(() -> suspend.recordSuspendStep(entry()))
        .isInstanceOf(IllegalStateException.class);
  }
}
