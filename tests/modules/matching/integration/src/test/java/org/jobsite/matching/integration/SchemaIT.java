package org.jobsite.matching.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.jobsite.matching.application.query.GetMatchingPolicyHistory;
import org.jobsite.matching.contracts.api.MatchingPolicyView;
import org.jobsite.matching.integration.support.MatchingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Flyway schema {@code matching}: T-BC11-I01, I03, I14 (INV-BC11-03, R24). */
class SchemaIT extends MatchingIntegrationTest {

  private static final List<String> TABLES =
      List.of(
          "seeker_matching_view",
          "seeker_matching_skill",
          "seeker_matching_location",
          "job_matching_view",
          "behavior_signal",
          "match_outcome",
          "matching_policy",
          "matching_policy_version",
          "match",
          "shortlist",
          "shortlist_entry",
          "shortlist_removed_seeker",
          "talent_pool",
          "talent_pool_member",
          "job_qualification_requirement",
          "jqr_mandatory_skill",
          "recommendation",
          "recalculation_task",
          "weekly_batch_run",
          "purged_seeker",
          "outbox",
          "inbox");

  @Test
  @DisplayName(
      "T-BC11-I01 the migration created every table of package §11 (including the purge tombstone, the inbox and the outbox) in schema matching, and nothing else is in the way of the test composition root")
  void migrationCreatedTheTables() {
    List<String> present =
        jdbc.sql("SELECT table_name FROM information_schema.tables WHERE table_schema = 'matching'")
            .query(String.class)
            .list();

    assertThat(present).containsAll(TABLES);
  }

  @Test
  @DisplayName(
      "T-BC11-I01 the seed policy is version 1 of PLATFORM: threshold 60, shortlist size 100, reason 'initial policy', no author, not a rollback; its weights are SKILLS 0.40, EXPERIENCE 0.20, EDUCATION 0.15, LOCATION 0.10, SALARY 0.10, TRAINING 0.05; exactly one version is ACTIVE")
  void seedPolicyIsPresent() {
    var row =
        jdbc.sql(
                "SELECT threshold, shortlist_size, reason, changed_by, rolled_back_from"
                    + " FROM matching.matching_policy_version WHERE policy_id = 'PLATFORM' AND number = 1")
            .query()
            .singleRow();
    assertThat(((Number) row.get("threshold")).intValue()).isEqualTo(60);
    assertThat(((Number) row.get("shortlist_size")).intValue()).isEqualTo(100);
    assertThat(row.get("reason")).isEqualTo("initial policy");
    assertThat(row.get("changed_by")).isNull();
    assertThat(row.get("rolled_back_from")).isNull();
    assertThat(count("SELECT count(*) FROM matching.matching_policy WHERE id = 'PLATFORM'"))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM matching.matching_policy_version WHERE policy_id ="
                    + " 'PLATFORM' AND status = 'ACTIVE'"))
        .isOne();

    List<MatchingPolicyView> history = assertSuccess(queries.ask(new GetMatchingPolicyHistory()));
    MatchingPolicyView first = history.get(history.size() - 1);
    assertThat(first.version()).isEqualTo(1);
    assertThat(first.weights().get("SKILLS")).isEqualByComparingTo("0.40");
    assertThat(first.weights().get("EXPERIENCE")).isEqualByComparingTo("0.20");
    assertThat(first.weights().get("EDUCATION")).isEqualByComparingTo("0.15");
    assertThat(first.weights().get("LOCATION")).isEqualByComparingTo("0.10");
    assertThat(first.weights().get("SALARY")).isEqualByComparingTo("0.10");
    assertThat(first.weights().get("TRAINING")).isEqualByComparingTo("0.05");
  }

  @Test
  @DisplayName(
      "T-BC11-I03 INV-BC11-03 a second ACTIVE policy version inserted directly violates uq_mpv_active; a threshold of 101 violates the check")
  void onlyOneActiveVersion() {
    assertThatThrownBy(() ->
            jdbc.sql(
                    "INSERT INTO matching.matching_policy_version (policy_id, number, weights,"
                        + " threshold, shortlist_size, status, changed_at, reason) VALUES"
                        + " ('PLATFORM', 90001, '{}'::jsonb, 60, 100, 'ACTIVE', now(), 'it')")
                .update())
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("uq_mpv_active");

    assertThatThrownBy(() ->
            jdbc.sql(
                    "INSERT INTO matching.matching_policy_version (policy_id, number, weights,"
                        + " threshold, shortlist_size, status, changed_at, reason) VALUES"
                        + " ('PLATFORM', 90002, '{}'::jsonb, 101, 100, 'SUPERSEDED', now(), 'it')")
                .update())
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("violates check constraint");

    assertThat(count("SELECT count(*) FROM matching.matching_policy_version WHERE number >= 90000"))
        .isZero();
  }

  @Test
  @DisplayName(
      "T-BC11-I03 a match score outside 0..100 violates the check; the pending-task debounce index rejects a second PENDING task of the same type and target")
  void checksAndDebounceIndex() {
    UUID seeker = UUID.randomUUID();
    UUID job = UUID.randomUUID();
    String insert =
        "INSERT INTO matching.match (job_seeker_id, job_posting_id, overall_score, breakdown,"
            + " fit_insight, policy_version, seeker_profile_version, job_profile_version, state,"
            + " computed_at, version) VALUES (?, ?, 101, '{}'::jsonb, '{}'::jsonb, 1, 1, 1,"
            + " 'BELOW_THRESHOLD', now(), 0)";
    assertThatThrownBy(() -> jdbc.sql(insert).param(1, seeker).param(2, job).update())
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("violates check constraint");

    String task =
        "INSERT INTO matching.recalculation_task (task_type, target_id, status, available_at,"
            + " created_at) VALUES ('SEEKER', ?, 'PENDING', now(), now())";
    jdbc.sql(task).param(1, seeker).update();
    assertThatThrownBy(() -> jdbc.sql(task).param(1, seeker).update())
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("uq_task_pending");
    jdbc.sql("DELETE FROM matching.recalculation_task WHERE target_id = ?")
        .param(1, seeker)
        .update();
  }

  @Test
  @DisplayName(
      "T-BC11-I14 R24 no foreign key of a matching table points to another schema, while the child tables do reference their parents inside the schema")
  void noCrossSchemaForeignKeys() {
    String fks =
        "SELECT count(*) FROM pg_constraint c"
            + " JOIN pg_class t ON t.oid = c.conrelid JOIN pg_namespace n ON n.oid = t.relnamespace"
            + " JOIN pg_class r ON r.oid = c.confrelid JOIN pg_namespace rn ON rn.oid = r.relnamespace"
            + " WHERE c.contype = 'f' AND n.nspname = 'matching'";

    assertThat(count(fks + " AND rn.nspname <> 'matching'")).isZero();
    assertThat(count(fks + " AND rn.nspname = 'matching'"))
        .as("parent/child FKs inside the schema")
        .isGreaterThanOrEqualTo(5);
    assertThat(
            count(
                "SELECT count(*) FROM pg_constraint c JOIN pg_class t ON t.oid = c.conrelid JOIN"
                    + " pg_namespace n ON n.oid = t.relnamespace JOIN pg_class r ON r.oid ="
                    + " c.confrelid JOIN pg_namespace rn ON rn.oid = r.relnamespace WHERE c.contype ="
                    + " 'f' AND rn.nspname = 'matching' AND n.nspname <> 'matching'"))
        .isZero();
  }

  @Test
  @DisplayName(
      "T-BC11-I07 the ranking indexes of package §11 exist: ix_match_seeker and ix_match_job on match, ix_smv_candidate on seeker_matching_view")
  void rankingIndexesExist() {
    List<String> indexes =
        jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'matching'")
            .query(String.class)
            .list();

    assertThat(indexes)
        .contains("ix_match_seeker", "ix_match_job", "ix_smv_candidate", "ix_task_ready");
  }
}
