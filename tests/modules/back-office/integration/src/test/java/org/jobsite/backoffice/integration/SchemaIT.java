package org.jobsite.backoffice.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.backoffice.integration.support.BackOfficeIntegrationTest;
import org.jobsite.backoffice.integration.support.SeedSettings;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Flyway schema {@code back_office}: T-BC14-I01 (INV-BC14-01, 11, 14; R24) and T-BC14-I02
 * (INV-BC14-02).
 */
class SchemaIT extends BackOfficeIntegrationTest {

  private static final List<String> TABLES =
      List.of(
          "admin_audit_entry",
          "system_setting",
          "system_setting_change",
          "moderation_case",
          "verification_queue_entry",
          "onboarded_partner",
          "admin_follow_up",
          "outbox",
          "inbox");

  private UUID insertAudit(UUID admin, String targetId) {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "INSERT INTO back_office.admin_audit_entry (id, admin_id, action, target_type,"
                + " target_id, reason, outcome, source, correlation_id, at) VALUES (?, ?,"
                + " 'APPROVE_EMPLOYER_VERIFICATION', 'EMPLOYER', ?, 'first reason', 'ACCEPTED',"
                + " 'ADMIN_COMMAND', ?, ?)")
        .param(1, id)
        .param(2, admin)
        .param(3, targetId)
        .param(4, UUID.randomUUID())
        .param(5, Timestamp.from(clock.instant()))
        .update();
    return id;
  }

  @Test
  @DisplayName(
      "T-BC14-I01 the migrations V1 to V5 created every table of package 11 in schema back_office, together with the kernel outbox and inbox, and the sla_warned_at column of the queue")
  void migrationCreatedTheTables() {
    List<String> present =
        jdbc.sql(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'back_office'")
            .query(String.class)
            .list();
    List<String> queueColumns =
        jdbc.sql(
                "SELECT column_name FROM information_schema.columns WHERE table_schema ="
                    + " 'back_office' AND table_name = 'verification_queue_entry'")
            .query(String.class)
            .list();

    assertThat(present).containsAll(TABLES);
    assertThat(queueColumns)
        .contains(
            "employer_id",
            "reason",
            "state",
            "enqueued_at",
            "last_officer_id",
            "last_action_at",
            "sla_warned_at");
  }

  @Test
  @DisplayName(
      "T-BC14-I01 the indexes and unique keys of package 11 exist: the five audit indexes, uq_audit_owner_event (partial, OWNER_EVENT only), uq_follow_up, ix_follow_up_due (partial, PENDING only), ix_setting_change_key_at, ix_moderation_case_job, ix_vq_state_enqueued")
  void indexesExist() {
    List<String> names =
        jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'back_office'")
            .query(String.class)
            .list();
    String ownerEvent =
        jdbc.sql(
                "SELECT indexdef FROM pg_indexes WHERE schemaname = 'back_office' AND indexname = 'uq_audit_owner_event'")
            .query(String.class)
            .single();
    String due =
        jdbc.sql(
                "SELECT indexdef FROM pg_indexes WHERE schemaname = 'back_office' AND indexname = 'ix_follow_up_due'")
            .query(String.class)
            .single();

    assertThat(names)
        .contains(
            "ix_audit_admin_at",
            "ix_audit_action_at",
            "ix_audit_target",
            "ix_audit_at",
            "ix_audit_correlation",
            "uq_audit_owner_event",
            "uq_follow_up",
            "ix_follow_up_due",
            "ix_follow_up_status",
            "ix_setting_change_key_at",
            "ix_moderation_case_job",
            "ix_vq_state_enqueued");
    assertThat(ownerEvent).containsIgnoringCase("UNIQUE").contains("OWNER_EVENT");
    assertThat(due).contains("PENDING");
  }

  @Test
  @DisplayName(
      "T-BC14-I01 AC-BC14-14 G-XQ-15 exactly the 18 seeded settings of package 5.2: the 17 identity-access keys and cv-job-analysis.low-confidence-threshold = 70, with the types, ranges and defaults of the table; no notification.* key; every key has an Arabic and an English description")
  void seededSettings() {
    // the reset of the base class restored the defaults; no test leaves an extra setting behind
    List<Map<String, Object>> rows =
        jdbc.sql(
                "SELECT setting_key, value_type, value, min_value, max_value, description_ar,"
                    + " description_en FROM back_office.system_setting ORDER BY setting_key")
            .query()
            .listOfRows();

    assertThat(rows)
        .extracting(r -> (String) r.get("setting_key"))
        .containsExactlyInAnyOrderElementsOf(SeedSettings.ALL.keySet());
    assertThat(rows).hasSize(18);
    for (Map<String, Object> row : rows) {
      String key = (String) row.get("setting_key");
      SeedSettings.Seed seed = SeedSettings.ALL.get(key);
      assertThat(row.get("value_type")).as(key + " type").isEqualTo(seed.type());
      assertThat(row.get("value")).as(key + " default").isEqualTo(seed.value());
      assertThat(
              row.get("min_value") == null ? null : new BigDecimal(row.get("min_value").toString()))
          .as(key + " min")
          .satisfies(v -> {
            if (seed.min() == null) {
              assertThat(v).isNull();
            } else {
              assertThat(v).isEqualByComparingTo(seed.min());
            }
          });
      assertThat(
              row.get("max_value") == null ? null : new BigDecimal(row.get("max_value").toString()))
          .as(key + " max")
          .satisfies(v -> {
            if (seed.max() == null) {
              assertThat(v).isNull();
            } else {
              assertThat(v).isEqualByComparingTo(seed.max());
            }
          });
      assertThat((String) row.get("description_ar")).as(key + " AR").isNotBlank();
      assertThat((String) row.get("description_en")).as(key + " EN").isNotBlank();
    }
    assertThat(rows)
        .extracting(r -> (String) r.get("setting_key"))
        .noneMatch(k -> k.startsWith("notification."));
    assertThat(rows.stream().filter(r -> "BOOLEAN".equals(r.get("value_type")))).hasSize(4);
    assertThat(
            rows.stream()
                .filter(r ->
                    ((String) r.get("setting_key"))
                        .equals("identity-access.deletion-contact-grace-minutes"))
                .findFirst()
                .orElseThrow()
                .get("value"))
        .isEqualTo("60");
  }

  @Test
  @DisplayName(
      "T-BC14-I01 R24 no foreign key leaves schema back_office, and no table of another schema points into it; the only foreign key inside is system_setting_change to system_setting")
  void noCrossSchemaForeignKeys() {
    List<Map<String, Object>> fks =
        jdbc.sql(
                "SELECT c.conname, n1.nspname AS from_schema, n2.nspname AS to_schema, r1.relname AS"
                    + " from_table, r2.relname AS to_table FROM pg_constraint c JOIN pg_class r1 ON"
                    + " r1.oid = c.conrelid JOIN pg_namespace n1 ON n1.oid = r1.relnamespace JOIN"
                    + " pg_class r2 ON r2.oid = c.confrelid JOIN pg_namespace n2 ON n2.oid ="
                    + " r2.relnamespace WHERE c.contype = 'f' AND (n1.nspname = 'back_office' OR"
                    + " n2.nspname = 'back_office')")
            .query()
            .listOfRows();

    assertThat(fks)
        .allSatisfy(fk -> assertThat(fk.get("from_schema")).isEqualTo(fk.get("to_schema")));
    assertThat(fks)
        .extracting(fk -> fk.get("from_table") + "->" + fk.get("to_table"))
        .containsExactly("system_setting_change->system_setting");
  }

  @Test
  @DisplayName(
      "T-BC14-I02 INV-BC14-02 the audit table is insert-only: UPDATE and DELETE through JDBC fail with the trigger message \"audit entries are immutable\" and the row is unchanged")
  void auditRowsAreImmutable() {
    UUID admin = UUID.randomUUID();
    UUID id = insertAudit(admin, UUID.randomUUID().toString());

    assertThatThrownBy(() ->
            jdbc.sql("UPDATE back_office.admin_audit_entry SET reason = 'edited' WHERE id = ?")
                .param(1, id)
                .update())
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("audit entries are immutable");
    assertThatThrownBy(() ->
            jdbc.sql("DELETE FROM back_office.admin_audit_entry WHERE id = ?")
                .param(1, id)
                .update())
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("audit entries are immutable");

    assertThat(row("SELECT reason, admin_id FROM back_office.admin_audit_entry WHERE id = ?", id))
        .containsEntry("reason", "first reason")
        .containsEntry("admin_id", admin);
  }

  @Test
  @DisplayName(
      "T-BC14-I02 INV-BC14-11 uq_audit_owner_event: a second OWNER_EVENT row for the same action, target type and target id is rejected, while ADMIN_COMMAND rows for the same triple are not limited")
  void ownerEventUniqueness() {
    String target = "v" + UUID.randomUUID();
    String sql =
        "INSERT INTO back_office.admin_audit_entry (id, admin_id, action, target_type, target_id,"
            + " outcome, source, correlation_id, at) VALUES (?, ?, 'MATCHING_WEIGHTS_CHANGED',"
            + " 'MATCHING_POLICY', ?, 'ACCEPTED', ?, ?, ?)";
    Timestamp now = Timestamp.from(clock.instant());
    jdbc.sql(sql)
        .param(1, UUID.randomUUID())
        .param(2, UUID.randomUUID())
        .param(3, target)
        .param(4, "OWNER_EVENT")
        .param(5, UUID.randomUUID())
        .param(6, now)
        .update();

    assertThatThrownBy(() ->
            jdbc.sql(sql)
                .param(1, UUID.randomUUID())
                .param(2, UUID.randomUUID())
                .param(3, target)
                .param(4, "OWNER_EVENT")
                .param(5, UUID.randomUUID())
                .param(6, now)
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);
    jdbc.sql(sql)
        .param(1, UUID.randomUUID())
        .param(2, UUID.randomUUID())
        .param(3, target)
        .param(4, "ADMIN_COMMAND")
        .param(5, UUID.randomUUID())
        .param(6, now)
        .update();
    jdbc.sql(sql)
        .param(1, UUID.randomUUID())
        .param(2, UUID.randomUUID())
        .param(3, target)
        .param(4, "ADMIN_COMMAND")
        .param(5, UUID.randomUUID())
        .param(6, now)
        .update();

    assertThat(auditRowsOfTarget(target)).isEqualTo(3);
  }

  @Test
  @DisplayName(
      "T-BC14-I12 INV-BC14-14 uq_follow_up: a second row for the same (correlation id, action, target account) is rejected")
  void followUpUniqueness() {
    UUID correlation = UUID.randomUUID();
    UUID target = UUID.randomUUID();
    String sql =
        "INSERT INTO back_office.admin_follow_up (id, correlation_id, action, target_user_account_id,"
            + " reason_code, admin_id, status, attempts, next_attempt_at, created_at, updated_at)"
            + " VALUES (?, ?, 'DISABLE_USER_ACCOUNT', ?, 'BANNED', ?, 'PENDING', 0, ?, ?, ?)";
    Timestamp now = Timestamp.from(Instant.parse("2026-12-23T09:00:00Z"));
    jdbc.sql(sql)
        .param(1, UUID.randomUUID())
        .param(2, correlation)
        .param(3, target)
        .param(4, UUID.randomUUID())
        .param(5, now)
        .param(6, now)
        .param(7, now)
        .update();

    assertThatThrownBy(() ->
            jdbc.sql(sql)
                .param(1, UUID.randomUUID())
                .param(2, correlation)
                .param(3, target)
                .param(4, UUID.randomUUID())
                .param(5, now)
                .param(6, now)
                .param(7, now)
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
