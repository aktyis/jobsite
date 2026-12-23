package org.jobsite.identityaccess.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.identityaccess.integration.support.IdentityAccessIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;

/**
 * Slice S1 — Flyway V1–V3 on an empty database, append-only access log, one OPEN challenge per
 * purpose (package §11; T-BC01-I01, I04, I06).
 */
class SchemaIT extends IdentityAccessIntegrationTest {

  private static final List<String> TABLES =
      List.of(
          "user_account",
          "role_assignment",
          "otp_challenge",
          "user_session",
          "mfa_enrollment_ticket",
          "access_log_entry",
          "security_setting",
          "local_credential",
          "outbox",
          "inbox");

  @Test
  @DisplayName(
      "T-BC01-I01 Flyway creates schema identity_access with all §11 tables including the kernel outbox and inbox")
  void schemaMigrated() {
    List<String> tables =
        jdbc.sql(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'identity_access'"
                    + " AND table_type IN ('BASE TABLE', 'PARTITIONED TABLE')")
            .query(String.class)
            .list();
    List<String> partitioned =
        jdbc.sql(
                "SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace"
                    + " WHERE n.nspname = 'identity_access' AND c.relkind = 'p'")
            .query(String.class)
            .list();

    assertThat(tables)
        .containsAll(TABLES.stream().filter(t -> !t.equals("access_log_entry")).toList());
    assertThat(partitioned).contains("access_log_entry");
  }

  @Test
  @DisplayName(
      "T-BC01-I01 AC-BC01-40 V3 seeds the 17 identity-access.* security settings with the §11 defaults")
  void settingsSeeded() {
    Map<String, String> expected =
        Map.ofEntries(
            Map.entry("identity-access.password-min-length", "8"),
            Map.entry("identity-access.password-require-upper", "true"),
            Map.entry("identity-access.password-require-lower", "true"),
            Map.entry("identity-access.password-require-digit", "true"),
            Map.entry("identity-access.password-require-symbol", "false"),
            Map.entry("identity-access.lockout-max-failed-attempts", "5"),
            Map.entry("identity-access.lockout-duration-minutes", "15"),
            Map.entry("identity-access.otp-expiry-minutes", "5"),
            Map.entry("identity-access.otp-max-attempts", "5"),
            Map.entry("identity-access.otp-resend-min-interval-seconds", "60"),
            Map.entry("identity-access.otp-max-resends-per-hour", "5"),
            Map.entry("identity-access.reset-code-expiry-minutes", "10"),
            Map.entry("identity-access.email-link-expiry-hours", "24"),
            Map.entry("identity-access.session-timeout-minutes", "30"),
            Map.entry("identity-access.session-warning-seconds", "120"),
            Map.entry("identity-access.deletion-contact-grace-minutes", "60"),
            Map.entry("identity-access.access-log-retention-days", "365"));

    List<String> keys =
        jdbc.sql("SELECT setting_key FROM identity_access.security_setting")
            .query(String.class)
            .list();
    assertThat(keys).allMatch(k -> k.startsWith("identity-access."));
    assertThat(keys).containsAll(expected.keySet());
    // values as seeded (no test changes the seeded keys in the shared DB except through #39 in
    // IdentityPurgeIT, which restores them)
    List<Map<String, Object>> rows =
        jdbc.sql(
                "SELECT setting_key, setting_value, source_event_id FROM identity_access.security_setting"
                    + " WHERE source_event_id IS NULL")
            .query()
            .listOfRows();
    for (Map<String, Object> row : rows) {
      String key = (String) row.get("setting_key");
      if (expected.containsKey(key)) {
        assertThat(row.get("setting_value")).as(key).isEqualTo(expected.get(key));
      }
    }
  }

  @Test
  @DisplayName("T-BC01-I01 no foreign key of identity_access references another schema")
  void noCrossSchemaForeignKeys() {
    long crossSchema =
        count(
            "SELECT count(*) FROM information_schema.table_constraints tc"
                + " JOIN information_schema.constraint_column_usage ccu"
                + "   ON tc.constraint_name = ccu.constraint_name AND tc.constraint_schema = ccu.constraint_schema"
                + " WHERE tc.constraint_type = 'FOREIGN KEY' AND tc.table_schema = 'identity_access'"
                + " AND ccu.table_schema <> 'identity_access'");
    assertThat(crossSchema).isZero();
  }

  @Test
  @DisplayName(
      "T-BC01-I01 §11 indexes exist: partial unique email/mobile, ux_otp_open, purge due, access log")
  void indexesExist() {
    List<String> indexes =
        jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'identity_access'")
            .query(String.class)
            .list();
    assertThat(indexes)
        .contains(
            "ux_user_account_email",
            "ux_user_account_mobile",
            "ix_user_account_status",
            "ix_user_account_purge_due",
            "ux_otp_open",
            "ix_otp_issued",
            "ix_session_user",
            "ix_role_assignment_role");
    List<String> parentIndexes =
        jdbc.sql(
                "SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace"
                    + " WHERE n.nspname = 'identity_access' AND c.relkind = 'I'")
            .query(String.class)
            .list();
    assertThat(parentIndexes)
        .contains("ix_access_user_time", "ix_access_type_time", "ix_access_time");
  }

  private UUID insertAccessLogRow() {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "INSERT INTO identity_access.access_log_entry (entry_id, occurred_at, event_type, outcome)"
                + " VALUES (:id, now(), 'LOGIN_FAILED', 'FAILURE')")
        .param("id", id)
        .update();
    return id;
  }

  @Test
  @DisplayName("T-BC01-I04 AC-BC01-23 UPDATE on access_log_entry is rejected by the trigger")
  void accessLogNoUpdate() {
    UUID id = insertAccessLogRow();

    assertThatThrownBy(() ->
            jdbc.sql(
                    "UPDATE identity_access.access_log_entry SET outcome = 'SUCCESS' WHERE entry_id = :id")
                .param("id", id)
                .update())
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("append-only");
    assertThat(
            jdbc.sql("SELECT outcome FROM identity_access.access_log_entry WHERE entry_id = :id")
                .param("id", id)
                .query(String.class)
                .single())
        .isEqualTo("FAILURE");
  }

  @Test
  @DisplayName("T-BC01-I04 AC-BC01-23 DELETE on access_log_entry is rejected by the trigger")
  void accessLogNoDelete() {
    UUID id = insertAccessLogRow();

    assertThatThrownBy(() ->
            jdbc.sql("DELETE FROM identity_access.access_log_entry WHERE entry_id = :id")
                .param("id", id)
                .update())
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("append-only");
    assertThat(
            count("SELECT count(*) FROM identity_access.access_log_entry WHERE entry_id = ?", id))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC01-I06 INV-BC01-05 a second OPEN challenge for the same account and purpose violates ux_otp_open; a consumed one does not")
  void oneOpenChallenge() {
    var pending =
        givenPendingAccount(
            org.jobsite.identityaccess.contracts.events.AccountType.SEEKER,
            org.jobsite.buildingblocks.sharedkernel.Role.JOB_SEEKER);
    assertThat(
            count(
                "SELECT count(*) FROM identity_access.otp_challenge WHERE user_account_id = ?"
                    + " AND purpose = 'ACCOUNT_ACTIVATION' AND consumed_at IS NULL AND invalidated_at IS NULL",
                pending.id().value()))
        .isOne();
    String insert =
        "INSERT INTO identity_access.otp_challenge (challenge_id, user_account_id, purpose, secret_hash,"
            + " issued_at, expires_at, attempt_count, max_attempts, consumed_at)"
            + " VALUES (:c, :u, 'ACCOUNT_ACTIVATION', 'x', now(), now() + interval '5 minutes', 0, 5, :consumed)";

    jdbc.sql(insert)
        .param("c", UUID.randomUUID())
        .param("u", pending.id().value())
        .param("consumed", java.sql.Timestamp.from(java.time.Instant.now()))
        .update();
    assertThatThrownBy(() ->
            jdbc.sql(insert)
                .param("c", UUID.randomUUID())
                .param("u", pending.id().value())
                .param("consumed", null, java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .update())
        .isInstanceOf(DuplicateKeyException.class)
        .hasMessageContaining("ux_otp_open");
  }
}
