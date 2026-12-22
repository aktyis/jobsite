package org.jobsite.activitytracking.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.activitytracking.contracts.api.PurgeRunView;
import org.jobsite.activitytracking.integration.support.ActivityTrackingIntegrationTest;
import org.jobsite.buildingblocks.domain.Result;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S5 — the retention purge on the real database (T-BC10-A09, A10 at SQL level): per-type
 * cut-off across partitions, business records kept, per-type override and batch size from the
 * context properties (JOB_VIEWED = P90D, batch size 2), the stored purge_run row.
 */
class RetentionPurgeIT extends ActivityTrackingIntegrationTest {

  private Instant original;

  @BeforeEach
  void cleanSlate() {
    original = clock.instant();
    deleteAllRecords();
    jdbc.sql("DELETE FROM activity_tracking.purge_run").update();
  }

  @AfterEach
  void restoreClock() {
    clock.set(original);
  }

  private Instant ago(long days) {
    return clock.instant().minus(Duration.ofDays(days));
  }

  private UUID search(Instant at) {
    return insertRecord("CANDIDATE_SEARCHED", "EMPLOYER", newId(), at, "{\"resultCount\":\"3\"}");
  }

  /** How many of the given rows (this test's own) are still stored. */
  private long stored(List<UUID> ids) {
    return jdbc.sql("SELECT count(*) FROM activity_tracking.activity_record WHERE id IN (:ids)")
        .param("ids", ids)
        .query(Long.class)
        .single();
  }

  private Map<String, Object> latestRun() {
    return jdbc.sql(
            "SELECT status, error, finished_at, started_at, total_deleted, deleted_counts::text AS"
                + " counts FROM activity_tracking.purge_run ORDER BY started_at DESC LIMIT 1")
        .query()
        .singleRow();
  }

  @Test
  @DisplayName(
      "T-BC10-A09 AC-BC10-07 AC-BC10-08 INV-BC10-07 INV-BC10-08 rows in the default and monthly partitions: JOB_VIEWED 400 d, 100 d (the P90D override applies) and 10 d old; CANDIDATE_SEARCHED 400 d and 100 d; JOB_APPLIED 400 d and JOB_PUBLISHED 1000 d (business). The purge deletes the two old views and the old search only; one purge_run row COMPLETED with deleted_counts {JOB_VIEWED: 2, CANDIDATE_SEARCHED: 1}, total_deleted 3, started_at and finished_at set")
  void purgeAcrossPartitions() throws Exception {
    List<UUID> all = new ArrayList<>();
    all.add(insertRecord("JOB_VIEWED", ago(400)));
    all.add(insertRecord("JOB_VIEWED", ago(100)));
    UUID recentView = insertRecord("JOB_VIEWED", ago(10));
    all.add(search(ago(400)));
    UUID recentSearch = search(ago(100));
    UUID applied = insertRecord("JOB_APPLIED", ago(400));
    UUID published = insertRecord("JOB_PUBLISHED", ago(1000));
    all.addAll(List.of(recentView, recentSearch, applied, published));

    Result<PurgeRunView> result = retention.run(clock.instant());

    assertThat(result.isSuccess()).as(String.valueOf(result)).isTrue();
    assertThat(
            jdbc.sql("SELECT id FROM activity_tracking.activity_record").query(UUID.class).list())
        .containsExactlyInAnyOrder(recentView, recentSearch, applied, published);
    Map<String, Object> run = latestRun();
    assertThat(run.get("status")).isEqualTo("COMPLETED");
    assertThat(((Number) run.get("total_deleted")).longValue()).isEqualTo(3);
    JsonNode counts = objectMapper.readTree((String) run.get("counts"));
    assertThat(counts.path("JOB_VIEWED").asLong()).isEqualTo(2);
    assertThat(counts.path("CANDIDATE_SEARCHED").asLong()).isEqualTo(1);
    assertThat(run.get("finished_at")).isNotNull();
    assertThat(instantOf(run.get("started_at"))).isEqualTo(clock.instant());
    assertThat(result.value().status()).isEqualTo("COMPLETED");
    assertThat(result.value().totalDeleted()).isEqualTo(3);
    assertThat(purgeRunReader.recentRuns(5))
        .extracting(PurgeRunView::runId)
        .containsExactly(result.value().runId());
  }

  @Test
  @DisplayName(
      "Q-BC10-P05 batch size 2: 5 expired rows are deleted in batches (separate transactions) and counted in one COMPLETED run; a repeated run deletes nothing and is stored too")
  void batchedDelete() throws Exception {
    List<UUID> mine = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      mine.add(search(ago(400 + i)));
    }

    Result<PurgeRunView> first = retention.run(clock.instant());
    clock.advance(Duration.ofMinutes(1));
    Result<PurgeRunView> second = retention.run(clock.instant());

    assertThat(first.isSuccess()).isTrue();
    assertThat(first.value().deletedCounts()).containsEntry("CANDIDATE_SEARCHED", 5L);
    assertThat(second.value().totalDeleted()).isZero();
    assertThat(stored(mine)).isZero();
    assertThat(count("SELECT count(*) FROM activity_tracking.purge_run")).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC10-A10 Saga Catalog 'Activity retention' a database error while deleting (a trigger rejects deleting CANDIDATE_SEARCHED rows from the default partition): nothing is thrown, the run is stored FAILED with an error text and a finish time and the rows stay; after the cause is removed the next run is COMPLETED and deletes them")
  void failedRunIsStoredAndRetried() {
    List<UUID> mine = List.of(search(ago(400)), search(ago(401)));
    String fn = "it_fail_del_" + UUID.randomUUID().toString().replace("-", "");
    jdbc.sql(
            "CREATE FUNCTION activity_tracking."
                + fn
                + "() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF OLD.activity_type ="
                + " 'CANDIDATE_SEARCHED' THEN RAISE EXCEPTION 'it: forced delete failure'; END IF;"
                + " RETURN OLD; END $$")
        .update();
    jdbc.sql(
            "CREATE TRIGGER "
                + fn
                + " BEFORE DELETE ON activity_tracking.activity_record_default FOR EACH ROW"
                + " EXECUTE FUNCTION activity_tracking."
                + fn
                + "()")
        .update();
    try {
      assertThatCode(() -> retention.run(clock.instant())).doesNotThrowAnyException();

      Map<String, Object> run = latestRun();
      assertThat(run.get("status")).isEqualTo("FAILED");
      assertThat((String) run.get("error")).isNotBlank().hasSizeLessThanOrEqualTo(1000);
      assertThat(run.get("finished_at")).isNotNull();
      assertThat(stored(mine)).isEqualTo(2);
    } finally {
      jdbc.sql("DROP TRIGGER IF EXISTS " + fn + " ON activity_tracking.activity_record_default")
          .update();
      jdbc.sql("DROP FUNCTION IF EXISTS activity_tracking." + fn + "()").update();
    }

    clock.advance(Duration.ofDays(1));
    Result<PurgeRunView> retry = retention.run(clock.instant());

    assertThat(retry.isSuccess()).isTrue();
    assertThat(retry.value().status()).isEqualTo("COMPLETED");
    assertThat(retry.value().deletedCounts()).containsEntry("CANDIDATE_SEARCHED", 2L);
    assertThat(stored(mine)).isZero();
    assertThat(latestRun().get("status")).isEqualTo("COMPLETED");
    assertThat(count("SELECT count(*) FROM activity_tracking.purge_run")).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC10-A09 INV-BC10-08 a purge run row is never deleted by the purge itself: purge_run rows older than a year survive a run (the log is kept permanently)")
  void purgeRunLogIsKept() {
    jdbc.sql(
            "INSERT INTO activity_tracking.purge_run (id, started_at, finished_at, status,"
                + " deleted_counts, total_deleted) VALUES (:id, :s, :s, 'COMPLETED', '{}'::jsonb, 0)")
        .param("id", UUID.randomUUID())
        .param("s", java.sql.Timestamp.from(ago(800)))
        .update();

    retention.run(clock.instant());

    assertThat(count("SELECT count(*) FROM activity_tracking.purge_run")).isEqualTo(2);
  }
}
