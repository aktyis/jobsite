package org.jobsite.backoffice.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.jobsite.backoffice.contracts.events.ModerationActionRecorded;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminActionResult;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AuditSource;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Assertions on audit entries, their #38 and the step results that report them. */
public final class AuditAssertions {

  private AuditAssertions() {}

  /**
   * One accepted or rejected step: the audit entry carries who, what, target, outcome, source and
   * the time of the harness clock; the matching #38 repeats them and carries NO reason
   * (P3-BC14-PII).
   */
  public static void assertEntry(
      BackOfficeHarness h,
      AdminAuditEntry entry,
      Actor actor,
      AdminAction action,
      AuditTargetType targetType,
      String targetId,
      ActionOutcome outcome) {
    assertThat(entry.adminId()).as("admin").isEqualTo(BackOfficeHarness.adminOf(actor));
    assertThat(entry.action()).as("action").isEqualTo(action);
    assertThat(entry.targetType()).as("target type").isEqualTo(targetType);
    assertThat(entry.targetId()).as("target id").isEqualTo(targetId);
    assertThat(entry.outcome()).as("outcome").isEqualTo(outcome);
    assertThat(entry.source()).as("source").isEqualTo(AuditSource.ADMIN_COMMAND);
    assertThat(entry.at()).as("at").isEqualTo(h.clock.instant());
    assertThat(entry.correlationId()).as("correlation id").isNotNull();
    if (outcome == ActionOutcome.ACCEPTED) {
      assertThat(entry.ownerErrorCode()).as("owner error code of an accepted step").isNull();
    } else {
      assertThat(entry.ownerErrorCode()).as("owner error code of a rejected step").isNotBlank();
    }
    assertEvent(h, entry);
  }

  /** The #38 of the entry repeats its fields and has no reason. */
  public static ModerationActionRecorded assertEvent(BackOfficeHarness h, AdminAuditEntry entry) {
    ModerationActionRecorded event = h.recordedFor(entry);
    assertThat(event.adminId()).isEqualTo(entry.adminId());
    assertThat(event.action()).isEqualTo(entry.action().name());
    assertThat(event.targetType()).isEqualTo(entry.targetType().name());
    assertThat(event.targetId()).isEqualTo(entry.targetId());
    assertThat(event.outcome()).isEqualTo(entry.outcome().name());
    assertThat(event.at()).isEqualTo(entry.at());
    assertThat(event.reason())
        .as("#38 reason (free admin text stays in the audit row only)")
        .isNull();
    return event;
  }

  /** The step list reports the entries, in this order. */
  public static void assertSteps(CompositeAdminActionResult result, AdminAuditEntry... entries) {
    List<AdminActionResult<?>> steps = result.steps();
    assertThat(steps).as("steps").hasSize(entries.length);
    for (int i = 0; i < entries.length; i++) {
      assertThat(steps.get(i).auditEntryId())
          .as("step %d audit entry", i)
          .isEqualTo(entries[i].id());
      assertThat(steps.get(i).outcome()).as("step %d outcome", i).isEqualTo(entries[i].outcome());
      assertThat(steps.get(i).ownerErrorCode())
          .as("step %d code", i)
          .isEqualTo(entries[i].ownerErrorCode());
      assertThat(entries[i].correlationId())
          .as("step %d correlation", i)
          .isEqualTo(result.correlationId());
    }
  }
}
