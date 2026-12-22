package org.jobsite.cvjobanalysis.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.jobsite.cvjobanalysis.integration.support.CvJobAnalysisIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Slice S1 (S7 for {@code purged_seeker}): the Flyway schema {@code cv_job_analysis}. */
class SchemaIT extends CvJobAnalysisIntegrationTest {

  private static final List<String> TABLES =
      List.of(
          "parsed_resume",
          "extracted_field",
          "seeker_analysis",
          "seeker_analysis_code",
          "job_analysis",
          "job_analysis_code",
          "renormalization_task",
          "analysis_setting",
          "purged_seeker",
          "outbox",
          "inbox");

  private void insertParsedResume(UUID id, UUID resumeId, String status, String failureReason) {
    jdbc.sql(
            "INSERT INTO cv_job_analysis.parsed_resume (id, resume_id, job_seeker_id, document_id,"
                + " file_type, status, detected_language, taxonomy_version, failure_reason,"
                + " requested_at, completed_at, version) VALUES (:id, :resume, :seeker, :doc,"
                + " 'PDF', :status, NULL, NULL, :reason, now(), NULL, 0)")
        .param("id", id)
        .param("resume", resumeId)
        .param("seeker", UUID.randomUUID())
        .param("doc", UUID.randomUUID())
        .param("status", status)
        .param("reason", failureReason)
        .update();
  }

  private void insertField(
      UUID resume, int ordinal, int confidence, String state, String corrected) {
    jdbc.sql(
            "INSERT INTO cv_job_analysis.extracted_field (id, parsed_resume_id, ordinal, section,"
                + " raw_value, normalized_skill_code, confidence, needs_review, review_state,"
                + " corrected_value, decided_at) VALUES (:id, :p, :o, 'SKILL', 'Excel', NULL, :c,"
                + " false, :s, :v, NULL)")
        .param("id", UUID.randomUUID())
        .param("p", resume)
        .param("o", ordinal)
        .param("c", confidence)
        .param("s", state)
        .param("v", corrected)
        .update();
  }

  @Test
  @DisplayName(
      "T-BC09-I01 on an empty database the kernel migration and V1 / V2 create every table of package §11 in schema cv_job_analysis")
  void tablesExist() {
    List<String> found =
        jdbc.sql(
                "SELECT table_name FROM information_schema.tables WHERE table_schema ="
                    + " 'cv_job_analysis'")
            .query(String.class)
            .list();

    assertThat(found).containsAll(TABLES);
  }

  @Test
  @DisplayName(
      "T-BC09-I01 the setting row cv-job-analysis.low-confidence-threshold is seeded with 70")
  void settingIsSeeded() {
    String value =
        jdbc.sql(
                "SELECT setting_value FROM cv_job_analysis.analysis_setting WHERE setting_key ="
                    + " 'cv-job-analysis.low-confidence-threshold'")
            .query(String.class)
            .single();

    assertThat(value).isEqualTo("70");
  }

  @Test
  @DisplayName(
      "T-BC09-I07 INV-BC09-08 two parsed resumes for the same resume_id violate uq_parsed_resume_resume")
  void resumeIsUnique() {
    UUID resume = UUID.randomUUID();
    insertParsedResume(UUID.randomUUID(), resume, "REQUESTED", null);

    assertThatThrownBy(() -> insertParsedResume(UUID.randomUUID(), resume, "REQUESTED", null))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("uq_parsed_resume_resume");
  }

  @Test
  @DisplayName(
      "T-BC09-I07 the §11 indexes exist: ix_parsed_resume_seeker, uq_extracted_field_ordinal, ix_seeker_analysis_code, ix_job_analysis_code, uq_renorm_task, ix_renorm_pending")
  void indexesExist() {
    List<String> names =
        jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'cv_job_analysis'")
            .query(String.class)
            .list();

    assertThat(names)
        .contains(
            "uq_parsed_resume_resume",
            "ix_parsed_resume_seeker",
            "uq_extracted_field_ordinal",
            "ix_seeker_analysis_code",
            "ix_job_analysis_code",
            "uq_renorm_task",
            "ix_renorm_pending");
  }

  @Test
  @DisplayName(
      "T-BC09-I07 INV-BC09-03 the checks: status vocabulary, FAILED iff a failure reason, confidence 0..100, CORRECTED iff a corrected value")
  void checkConstraints() {
    assertThatThrownBy(
            () -> insertParsedResume(UUID.randomUUID(), UUID.randomUUID(), "BOGUS", null))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(
            () -> insertParsedResume(UUID.randomUUID(), UUID.randomUUID(), "FAILED", null))
        .as("FAILED needs a reason")
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() ->
            insertParsedResume(UUID.randomUUID(), UUID.randomUUID(), "PARSED", "PARSER_ERROR"))
        .as("only FAILED has a reason")
        .isInstanceOf(DataIntegrityViolationException.class);
    insertParsedResume(UUID.randomUUID(), UUID.randomUUID(), "FAILED", "NO_TEXT");

    UUID p = UUID.randomUUID();
    insertParsedResume(p, UUID.randomUUID(), "PARSED", null);
    insertField(p, 0, 0, "SUGGESTED", null);
    insertField(p, 1, 100, "CORRECTED", "Microsoft Excel");
    assertThatThrownBy(() -> insertField(p, 2, 101, "SUGGESTED", null))
        .as("confidence <= 100")
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> insertField(p, 3, -1, "SUGGESTED", null))
        .as("confidence >= 0")
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> insertField(p, 4, 50, "CORRECTED", null))
        .as("CORRECTED needs a value")
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> insertField(p, 5, 50, "ACCEPTED", "stray value"))
        .as("only CORRECTED has a value")
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> insertField(p, 0, 50, "SUGGESTED", null))
        .as("ordinal is unique within the resume")
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("T-BC09-I07 deleting a parsed_resume deletes its extracted_field rows (cascade)")
  void fieldsCascade() {
    UUID p = UUID.randomUUID();
    insertParsedResume(p, UUID.randomUUID(), "PARSED", null);
    insertField(p, 0, 80, "SUGGESTED", null);
    insertField(p, 1, 80, "SUGGESTED", null);

    jdbc.sql("DELETE FROM cv_job_analysis.parsed_resume WHERE id = :id").param("id", p).update();

    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.extracted_field WHERE parsed_resume_id = ?",
                p))
        .isZero();
  }

  @Test
  @DisplayName(
      "T-BC09-I10 R24 no foreign key leaves the schema; the in-schema keys (fields, code indexes) exist")
  void noForeignKeyLeavesTheSchema() {
    long leaving =
        count(
            "SELECT count(*) FROM pg_constraint c"
                + " JOIN pg_class t ON t.oid = c.conrelid JOIN pg_namespace n ON n.oid = t.relnamespace"
                + " JOIN pg_class r ON r.oid = c.confrelid JOIN pg_namespace rn ON rn.oid = r.relnamespace"
                + " WHERE c.contype = 'f' AND n.nspname = 'cv_job_analysis'"
                + " AND rn.nspname <> 'cv_job_analysis'");
    long inside =
        count(
            "SELECT count(*) FROM pg_constraint c"
                + " JOIN pg_class t ON t.oid = c.conrelid JOIN pg_namespace n ON n.oid = t.relnamespace"
                + " JOIN pg_class r ON r.oid = c.confrelid JOIN pg_namespace rn ON rn.oid = r.relnamespace"
                + " WHERE c.contype = 'f' AND n.nspname = 'cv_job_analysis'"
                + " AND rn.nspname = 'cv_job_analysis'");

    assertThat(leaving).isZero();
    assertThat(inside)
        .as("extracted_field, seeker_analysis_code, job_analysis_code")
        .isGreaterThanOrEqualTo(3);
  }
}
