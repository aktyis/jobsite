package org.jobsite.jobseekerprofile.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.jobsite.jobseekerprofile.integration.support.JobSeekerProfileIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 (S1, S2) — Flyway V1–V3 on an empty database plus the kernel outbox/inbox (package §11;
 * T-BC04-I01; Q-BC04-PL-02, -03, -04).
 */
class SchemaIT extends JobSeekerProfileIntegrationTest {

  private static final List<String> TABLES =
      List.of(
          "job_seeker",
          "education_entry",
          "experience_entry",
          "skill_entry",
          "training_entry",
          "social_link",
          "resume",
          "profile_suggestion",
          "parse_decision",
          "supplementary_document",
          "account_deletion",
          "account_deletion_ack",
          "retired_skill_task",
          "outbox",
          "inbox");

  private Map<String, String> nullability(String table) {
    return jdbc
        .sql(
            "SELECT column_name, is_nullable FROM information_schema.columns"
                + " WHERE table_schema = 'job_seeker_profile' AND table_name = :t")
        .param("t", table)
        .query((rs, i) -> Map.entry(rs.getString(1), rs.getString(2)))
        .list()
        .stream()
        .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
  }

  @Test
  @DisplayName(
      "T-BC04-I01 Flyway creates schema job_seeker_profile with every §11 table, retired_skill_task (V3) and the kernel outbox and inbox")
  void tablesExist() {
    List<String> tables =
        jdbc.sql(
                "SELECT table_name FROM information_schema.tables"
                    + " WHERE table_schema = 'job_seeker_profile' AND table_type = 'BASE TABLE'")
            .query(String.class)
            .list();

    assertThat(tables).containsAll(TABLES);
  }

  @Test
  @DisplayName(
      "T-BC04-I01 §11 indexes exist: partial unique email / mobile / public link token, status, uq_skill_entry, skill code, current resume, parse decision by resume, open deletions")
  void indexesExist() {
    List<String> indexes =
        jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'job_seeker_profile'")
            .query(String.class)
            .list();

    assertThat(indexes)
        .contains(
            "uq_job_seeker_email",
            "uq_job_seeker_mobile",
            "uq_job_seeker_public_link_token",
            "ix_job_seeker_status",
            "ix_education_seeker",
            "uq_skill_entry",
            "ix_skill_entry_code",
            "uq_resume_current",
            "ix_parse_decision_resume",
            "ix_supp_doc_seeker",
            "ix_account_deletion_open",
            "ix_account_deletion_requested");
  }

  @Test
  @DisplayName(
      "T-BC04-I01 T-SAGA-AccountDeletion-03 account_deletion has last_retry_at and escalated_at (nullable) and the origin_event_id / origin_correlation_id columns (not null, Q-BC04-PL-04)")
  void accountDeletionColumns() {
    Map<String, String> columns = nullability("account_deletion");

    assertThat(columns)
        .containsEntry("last_retry_at", "YES")
        .containsEntry("escalated_at", "YES")
        .containsEntry("completed_at", "YES")
        .containsEntry("origin_event_id", "NO")
        .containsEntry("origin_correlation_id", "NO")
        .containsEntry("deadline_at", "NO")
        .containsEntry("retry_count", "NO")
        .containsEntry("version", "NO");
    assertThat(nullability("account_deletion_ack"))
        .containsKeys("job_seeker_id", "context", "purged_at", "source_event_id", "recorded_at");
    assertThat(nullability("retired_skill_task"))
        .containsKeys("job_seeker_id", "taxonomy_version", "skill_codes", "created_at");
  }

  @Test
  @DisplayName(
      "T-BC04-I01 personal-data columns of job_seeker are nullable (cleared on DELETED, INV-BC04-15); the uniqueness indexes are partial")
  void personalDataNullable() {
    assertThat(nullability("job_seeker"))
        .containsEntry("first_name", "YES")
        .containsEntry("last_name", "YES")
        .containsEntry("email", "YES")
        .containsEntry("mobile", "YES")
        .containsEntry("gender", "YES")
        .containsEntry("account_status", "NO")
        .containsEntry("version", "NO");
    List<String> partial =
        jdbc.sql(
                "SELECT indexname FROM pg_indexes WHERE schemaname = 'job_seeker_profile'"
                    + " AND indexdef ILIKE '%WHERE%'")
            .query(String.class)
            .list();
    assertThat(partial)
        .contains("uq_job_seeker_email", "uq_job_seeker_mobile", "uq_resume_current");
  }

  @Test
  @DisplayName("T-BC04-I01 no foreign key of job_seeker_profile references another schema")
  void noCrossSchemaForeignKeys() {
    long crossSchema =
        count(
            "SELECT count(*) FROM information_schema.table_constraints tc"
                + " JOIN information_schema.constraint_column_usage ccu"
                + "   ON tc.constraint_name = ccu.constraint_name"
                + "  AND tc.constraint_schema = ccu.constraint_schema"
                + " WHERE tc.constraint_type = 'FOREIGN KEY'"
                + " AND tc.table_schema = 'job_seeker_profile'"
                + " AND ccu.table_schema <> 'job_seeker_profile'");
    assertThat(crossSchema).isZero();
  }
}
