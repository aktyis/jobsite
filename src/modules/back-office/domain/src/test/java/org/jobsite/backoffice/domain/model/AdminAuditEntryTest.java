package org.jobsite.backoffice.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AdminAuditEntryTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private final AdminAuditEntryId id = new AdminAuditEntryId(UUID.randomUUID());
  private final AdminId admin = new AdminId(UUID.randomUUID());
  private final UUID correlation = UUID.randomUUID();

  private AdminAuditEntry record(ActionOutcome outcome, String code) {
    return AdminAuditEntry.record(
        id,
        admin,
        AdminAction.BAN_EMPLOYER,
        AuditTargetType.EMPLOYER,
        "target",
        "fraud",
        "b",
        "a",
        outcome,
        code,
        AuditSource.ADMIN_COMMAND,
        correlation,
        NOW);
  }

  @Test
  @DisplayName("T-BC14-U01 record sets every field, raises AdminActionAudited, exposes no mutator")
  void recordSetsFieldsAndRaises() {
    AdminAuditEntry entry = record(ActionOutcome.ACCEPTED, null);

    assertThat(entry.id()).isEqualTo(id);
    assertThat(entry.adminId()).isEqualTo(admin);
    assertThat(entry.action()).isEqualTo(AdminAction.BAN_EMPLOYER);
    assertThat(entry.targetType()).isEqualTo(AuditTargetType.EMPLOYER);
    assertThat(entry.targetId()).isEqualTo("target");
    assertThat(entry.reason()).isEqualTo("fraud");
    assertThat(entry.before()).isEqualTo("b");
    assertThat(entry.after()).isEqualTo("a");
    assertThat(entry.outcome()).isEqualTo(ActionOutcome.ACCEPTED);
    assertThat(entry.ownerErrorCode()).isNull();
    assertThat(entry.source()).isEqualTo(AuditSource.ADMIN_COMMAND);
    assertThat(entry.correlationId()).isEqualTo(correlation);
    assertThat(entry.at()).isEqualTo(NOW);
    assertThat(entry.domainEvents()).hasSize(1);
    assertThat(entry.domainEvents().get(0))
        .isInstanceOf(org.jobsite.backoffice.domain.event.AdminActionAudited.class);

    assertThat(
            Arrays.stream(AdminAuditEntry.class.getDeclaredMethods())
                .filter(m ->
                    Modifier.isPublic(m.getModifiers()) && !Modifier.isStatic(m.getModifiers()))
                .map(Method::getName)
                .filter(
                    n -> n.startsWith("set") || n.startsWith("change") || n.startsWith("update")))
        .isEmpty();
  }

  @Test
  @DisplayName("T-BC14-U02 REJECTED needs an owner code, ACCEPTED has none")
  void outcomeAndCodeMustAgree() {
    assertThatThrownBy(() -> record(ActionOutcome.REJECTED, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> record(ActionOutcome.REJECTED, " "))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> record(ActionOutcome.ACCEPTED, "X"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(record(ActionOutcome.REJECTED, "OWNER_CODE").ownerErrorCode())
        .isEqualTo("OWNER_CODE");
  }

  @Test
  @DisplayName("rehydrate raises nothing and does not re-validate a stored row")
  void rehydrateRaisesNothing() {
    AdminAuditEntry entry =
        AdminAuditEntry.rehydrate(
            id,
            admin,
            AdminAction.BAN_EMPLOYER,
            AuditTargetType.EMPLOYER,
            "t",
            null,
            null,
            null,
            ActionOutcome.REJECTED,
            null,
            AuditSource.ADMIN_COMMAND,
            correlation,
            NOW,
            3L);

    assertThat(entry.domainEvents()).isEmpty();
    assertThat(entry.version()).isEqualTo(3L);
  }
}
