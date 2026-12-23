package org.jobsite.applicationtracking.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.applicationtracking.integration.support.ApplicationTrackingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Flyway schema {@code application_tracking}: T-BC13-I01 (INV-BC13-01, R24). */
class SchemaIT extends ApplicationTrackingIntegrationTest {

  private static final List<String> TABLES =
      List.of(
          "application",
          "application_status_change",
          "profile_snapshot",
          "pending_job_closure",
          "applicant_visibility",
          "purged_seeker",
          "outbox",
          "inbox");

  private final Instant at = Instant.parse("2026-12-23T09:00:00Z");

  @Test
  @DisplayName(
      "T-BC13-I01 the migrations V1 to V4 created every table of package §11 in schema application_tracking, together with the kernel outbox and inbox")
  void migrationCreatedTheTables() {
    List<String> present =
        jdbc.sql(
                "SELECT table_name FROM information_schema.tables WHERE table_schema ="
                    + " 'application_tracking'")
            .query(String.class)
            .list();

    assertThat(present).containsAll(TABLES);
  }

  @Test
  @DisplayName(
      "T-BC13-I01 the indexes of package §11 exist: ix_application_job_status, ix_application_seeker, ix_application_employer (employer_id, submitted_at desc, partial on purged = false) and ix_applicant_hidden (partial on hidden)")
  void indexesExist() {
    List<String> defs =
        jdbc.sql(
                "SELECT indexdef FROM pg_indexes WHERE schemaname = 'application_tracking' AND"
                    + " indexname = ?")
            .param(1, "ix_application_employer")
            .query(String.class)
            .list();
    List<String> hidden =
        jdbc.sql(
                "SELECT indexdef FROM pg_indexes WHERE schemaname = 'application_tracking' AND"
                    + " indexname = ?")
            .param(1, "ix_applicant_hidden")
            .query(String.class)
            .list();
    List<String> names =
        jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'application_tracking'")
            .query(String.class)
            .list();

    assertThat(names)
        .contains(
            "ix_application_job_status", "ix_application_seeker", "uq_application_seeker_job");
    assertThat(defs).hasSize(1);
    assertThat(defs.get(0)).contains("employer_id").contains("submitted_at DESC").contains("WHERE");
    assertThat(defs.get(0)).contains("purged");
    assertThat(hidden).hasSize(1);
    assertThat(hidden.get(0)).contains("job_seeker_id").contains("WHERE").contains("hidden");
  }

  @Test
  @DisplayName(
      "T-BC13-I01 INV-BC13-01 a second application row of the same seeker and job violates uq_application_seeker_job, while two purged rows (seeker NULL) of the same job do not collide")
  void uniquePairAndPurgedNulls() {
    UUID seeker = UUID.randomUUID();
    UUID job = UUID.randomUUID();
    UUID employer = UUID.randomUUID();
    insertApplication(UUID.randomUUID(), seeker, job, employer, "SUBMITTED", false, at);

    assertThatThrownBy(() ->
            insertApplication(UUID.randomUUID(), seeker, job, employer, "SUBMITTED", false, at))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("uq_application_seeker_job");

    insertApplication(UUID.randomUUID(), null, job, employer, "VIEWED", true, at);
    insertApplication(UUID.randomUUID(), null, job, employer, "SUBMITTED", true, at);
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application WHERE job_posting_id = ?",
                job))
        .isEqualTo(3);
  }

  @Test
  @DisplayName(
      "T-BC13-I01 profile_snapshot is one row per application (uq_profile_snapshot_application) and a status change row needs its application (FK inside the schema)")
  void childTablesReferenceTheApplication() {
    UUID application = UUID.randomUUID();
    insertApplication(
        application,
        UUID.randomUUID(),
        UUID.randomUUID(),
        UUID.randomUUID(),
        "SUBMITTED",
        false,
        at);
    String snapshot =
        "INSERT INTO application_tracking.profile_snapshot (id, application_id, profile_json,"
            + " profile_revision, captured_at) VALUES (?, ?, CAST('{}' AS jsonb), 1, now())";
    jdbc.sql(snapshot).param(1, UUID.randomUUID()).param(2, application).update();

    assertThatThrownBy(
            () -> jdbc.sql(snapshot).param(1, UUID.randomUUID()).param(2, application).update())
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("uq_profile_snapshot_application");
    assertThatThrownBy(() ->
            jdbc.sql(
                    "INSERT INTO application_tracking.application_status_change (application_id,"
                        + " sequence, to_status, actor_type, at) VALUES (?, 1, 'SUBMITTED',"
                        + " 'APPLICANT', now())")
                .param(1, UUID.randomUUID())
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName(
      "T-BC13-I01 R24 no foreign key of an application_tracking table points to another schema, while the two child tables do reference application inside the schema")
  void noCrossSchemaForeignKeys() {
    String fks =
        "SELECT count(*) FROM pg_constraint c"
            + " JOIN pg_class t ON t.oid = c.conrelid JOIN pg_namespace n ON n.oid = t.relnamespace"
            + " JOIN pg_class r ON r.oid = c.confrelid JOIN pg_namespace rn ON rn.oid = r.relnamespace"
            + " WHERE c.contype = 'f' AND n.nspname = 'application_tracking'";

    assertThat(count(fks + " AND rn.nspname <> 'application_tracking'")).isZero();
    assertThat(count(fks + " AND rn.nspname = 'application_tracking'")).isEqualTo(2);
    assertThat(
            count(
                "SELECT count(*) FROM pg_constraint c JOIN pg_class t ON t.oid = c.conrelid JOIN"
                    + " pg_namespace n ON n.oid = t.relnamespace JOIN pg_class r ON r.oid ="
                    + " c.confrelid JOIN pg_namespace rn ON rn.oid = r.relnamespace WHERE c.contype ="
                    + " 'f' AND rn.nspname = 'application_tracking' AND n.nspname <>"
                    + " 'application_tracking'"))
        .isZero();
  }
}
