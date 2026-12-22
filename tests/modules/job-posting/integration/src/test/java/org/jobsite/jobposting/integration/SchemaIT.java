package org.jobsite.jobposting.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.integration.support.JobPostingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S1 (+ S9 V2, S10 V3) — Flyway schema {@code job_posting} (package §11; kernel outbox/inbox,
 * Q-BC07-P04; history trigger, Q-BC07-P15; P3-BC07-C28 {@code moderator_note}; Q-BC07-P09 rank).
 */
class SchemaIT extends JobPostingIntegrationTest {

  private List<String> tables() {
    return jdbc.sql(
            "SELECT table_name FROM information_schema.tables WHERE table_schema = 'job_posting'")
        .query(String.class)
        .list();
  }

  private List<String> indexes() {
    return jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'job_posting'")
        .query(String.class)
        .list();
  }

  private String indexDef(String name) {
    return jdbc.sql(
            "SELECT indexdef FROM pg_indexes WHERE schemaname = 'job_posting' AND indexname = :n")
        .param("n", name)
        .query(String.class)
        .single();
  }

  private long columnCount(String table, String column) {
    return count(
        "SELECT count(*) FROM information_schema.columns WHERE table_schema = 'job_posting'"
            + " AND table_name = ? AND column_name = ?",
        table,
        column);
  }

  @Test
  @DisplayName(
      "T-BC07-I01 Flyway: schema job_posting with every §11 table, the pause and flag task tables, kernel outbox/inbox (status, last_error; no reject_code, Q-BC07-P04) and the named indexes")
  void tablesAndIndexes() {
    assertThat(tables())
        .contains(
            "job_posting",
            "job_posting_skill",
            "job_posting_language",
            "job_posting_status_history",
            "job_posting_flagged_code",
            "employer_pause_task",
            "retired_code_flag_task",
            "outbox",
            "inbox");
    assertThat(indexes())
        .contains(
            "uq_job_posting_partner_ref",
            "ix_job_posting_employer_status",
            "ix_job_posting_expiry",
            "ix_job_posting_status_published",
            "ix_job_posting_skill_code",
            "ix_pause_task_pending",
            "ix_pause_task_posting");
    assertThat(indexDef("uq_job_posting_partner_ref"))
        .containsIgnoringCase("UNIQUE")
        .contains("partner_id")
        .contains("external_job_ref")
        .contains("PARTNER");
    assertThat(indexDef("ix_job_posting_expiry"))
        .contains("status")
        .contains("auto_close")
        .contains("deadline_date");
    assertThat(indexDef("ix_job_posting_status_published"))
        .contains("status")
        .contains("published_at");
    assertThat(indexDef("ix_pause_task_pending")).contains("created_at").contains("PENDING");
    assertThat(columnCount("inbox", "status")).isOne();
    assertThat(columnCount("inbox", "last_error")).isOne();
    assertThat(columnCount("inbox", "reject_code")).isZero();
  }

  @Test
  @DisplayName(
      "T-BC07-I01 no foreign key leaves the job_posting schema; the child tables reference job_posting.id")
  void noForeignKeysOutside() {
    assertThat(
            count(
                "SELECT count(*) FROM information_schema.table_constraints tc"
                    + " JOIN information_schema.constraint_column_usage ccu"
                    + " ON tc.constraint_name = ccu.constraint_name AND tc.constraint_schema = ccu.constraint_schema"
                    + " WHERE tc.constraint_type = 'FOREIGN KEY' AND tc.table_schema = 'job_posting'"
                    + " AND ccu.table_schema <> 'job_posting'"))
        .isZero();
    assertThat(
            count(
                "SELECT count(*) FROM information_schema.table_constraints"
                    + " WHERE constraint_type = 'FOREIGN KEY' AND table_schema = 'job_posting'"
                    + " AND table_name IN ('job_posting_skill', 'job_posting_language',"
                    + " 'job_posting_status_history', 'job_posting_flagged_code')"))
        .isGreaterThanOrEqualTo(4);
  }

  @Test
  @DisplayName(
      "Q-BC07-P09 Q-BC07-P22 P3-BC07-C28 columns: education_level_rank, hiring_organization_name, moderator_note on the history; title_language / summary_language nullable for PARTNER only; source checks enforced")
  void columnsAndChecks() {
    assertThat(columnCount("job_posting", "education_level_rank")).isOne();
    assertThat(columnCount("job_posting", "hiring_organization_name")).isOne();
    assertThat(columnCount("job_posting_status_history", "moderator_note")).isOne();
    assertThat(columnCount("job_posting_status_history", "reason")).isOne();
    assertThat(columnCount("job_posting_flagged_code", "retired_in_version")).isOne();
    List<String> checks =
        jdbc.sql(
                "SELECT pg_get_constraintdef(oid) FROM pg_constraint"
                    + " WHERE conrelid = 'job_posting.job_posting'::regclass AND contype = 'c'")
            .query(String.class)
            .list();
    assertThat(checks)
        .anySatisfy(
            c -> assertThat(c).contains("source_type").contains("EMPLOYER").contains("PARTNER"));
    assertThat(checks).anySatisfy(c -> assertThat(c).contains("employer_id"));
    assertThat(checks).anySatisfy(c -> assertThat(c).contains("title_language"));
  }

  @Test
  @DisplayName(
      "Q-BC07-P15 AC-BC07-19 the status history is insert-only: UPDATE and DELETE on job_posting_status_history are refused by the trigger")
  void historyIsInsertOnly() {
    Emp e = newEmployer();
    JobPostingId id = createActive(e);

    assertThatThrownBy(() ->
            jdbc.sql(
                    "UPDATE job_posting.job_posting_status_history SET reason = 'x'"
                        + " WHERE job_posting_id = :id")
                .param("id", id.value())
                .update())
        .isInstanceOf(Exception.class);
    assertThatThrownBy(() ->
            jdbc.sql(
                    "DELETE FROM job_posting.job_posting_status_history WHERE job_posting_id = :id")
                .param("id", id.value())
                .update())
        .isInstanceOf(Exception.class);
    assertThat(
            count(
                "SELECT count(*) FROM job_posting.job_posting_status_history WHERE job_posting_id = ?",
                id.value()))
        .isEqualTo(2);
  }
}
