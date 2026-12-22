package org.jobsite.activitytracking.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jobsite.activitytracking.integration.support.ActivityTrackingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Slice S1 (+ S5 V3) — Flyway schema {@code activity_tracking} (package §11; kernel outbox/inbox,
 * Q-BC10-P03: no V4): T-BC10-I01, I02, and the uniqueness rule behind T-BC10-I03.
 */
class SchemaIT extends ActivityTrackingIntegrationTest {

  private List<String> tables() {
    return jdbc.sql(
            "SELECT table_name FROM information_schema.tables WHERE table_schema ="
                + " 'activity_tracking'")
        .query(String.class)
        .list();
  }

  private List<String> indexes() {
    return jdbc.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'activity_tracking'")
        .query(String.class)
        .list();
  }

  private String indexDef(String name) {
    return jdbc.sql(
            "SELECT indexdef FROM pg_indexes WHERE schemaname = 'activity_tracking' AND indexname"
                + " = :n")
        .param("n", name)
        .query(String.class)
        .single();
  }

  private List<String> columns(String table) {
    return jdbc.sql(
            "SELECT column_name FROM information_schema.columns WHERE table_schema ="
                + " 'activity_tracking' AND table_name = :t")
        .param("t", table)
        .query(String.class)
        .list();
  }

  @Test
  @DisplayName(
      "T-BC10-I01 Q-BC10-P03 Flyway V1-V3: schema activity_tracking with activity_record (partitioned by RANGE), its default partition, seeker_consent, purged_seeker, purge_run and the kernel outbox / inbox; no application_ref (G-XQ-08)")
  void tablesAndPartitioning() {
    assertThat(tables())
        .contains(
            "activity_record",
            "activity_record_default",
            "seeker_consent",
            "purged_seeker",
            "purge_run",
            "outbox",
            "inbox");
    assertThat(tables()).doesNotContain("application_ref");
    assertThat(
            jdbc.sql(
                    "SELECT pt.partstrat FROM pg_partitioned_table pt WHERE pt.partrelid ="
                        + " 'activity_tracking.activity_record'::regclass")
                .query(String.class)
                .single())
        .as("partition strategy")
        .isEqualTo("r");
    assertThat(
            jdbc.sql(
                    "SELECT pg_get_expr(c.relpartbound, c.oid) FROM pg_class c WHERE c.oid ="
                        + " 'activity_tracking.activity_record_default'::regclass")
                .query(String.class)
                .single())
        .isEqualTo("DEFAULT");
    assertThat(
            count(
                "SELECT count(*) FROM pg_inherits WHERE inhparent ="
                    + " 'activity_tracking.activity_record'::regclass"))
        .as("default partition plus the current and the next 2 months")
        .isGreaterThanOrEqualTo(4);
    assertThat(columns("inbox")).contains("status", "last_error", "handler_name");
  }

  @Test
  @DisplayName(
      "T-BC10-I01 package §11 columns of activity_record, seeker_consent, purged_seeker and purge_run; primary key (id, occurred_at)")
  void columnsAndKeys() {
    assertThat(columns("activity_record"))
        .containsExactlyInAnyOrder(
            "id",
            "actor_type",
            "actor_id",
            "guest_session_id",
            "subject_seeker_id",
            "activity_type",
            "target_type",
            "target_id",
            "details",
            "occurred_at",
            "source_event_id",
            "recorded_at",
            "anonymized");
    assertThat(columns("seeker_consent")).contains("job_seeker_id", "consent_given", "changed_at");
    assertThat(columns("purged_seeker")).containsExactlyInAnyOrder("job_seeker_id", "purged_at");
    assertThat(columns("purge_run"))
        .containsExactlyInAnyOrder(
            "id",
            "started_at",
            "finished_at",
            "status",
            "deleted_counts",
            "total_deleted",
            "error");
    assertThat(
            jdbc.sql(
                    "SELECT a.attname FROM pg_index i JOIN pg_attribute a ON a.attrelid ="
                        + " i.indrelid AND a.attnum = ANY(i.indkey) WHERE i.indrelid ="
                        + " 'activity_tracking.activity_record'::regclass AND i.indisprimary")
                .query(String.class)
                .list())
        .containsExactlyInAnyOrder("id", "occurred_at");
  }

  @Test
  @DisplayName(
      "T-BC10-I01 package §11 named indexes: uq_activity_source (source_event_id, occurred_at) unique; ix_activity_actor / ix_activity_subject partial on NOT NULL; ix_activity_type_time; ix_activity_target; ix_purge_run_started")
  void namedIndexes() {
    assertThat(indexes())
        .contains(
            "uq_activity_source",
            "ix_activity_actor",
            "ix_activity_subject",
            "ix_activity_type_time",
            "ix_activity_target",
            "ix_purge_run_started");
    assertThat(indexDef("uq_activity_source"))
        .containsIgnoringCase("UNIQUE")
        .contains("source_event_id")
        .contains("occurred_at");
    assertThat(indexDef("ix_activity_actor")).contains("actor_id").contains("IS NOT NULL");
    assertThat(indexDef("ix_activity_subject"))
        .contains("subject_seeker_id")
        .contains("IS NOT NULL");
    assertThat(indexDef("ix_activity_type_time")).contains("activity_type").contains("occurred_at");
    assertThat(indexDef("ix_activity_target"))
        .contains("target_type")
        .contains("target_id")
        .contains("activity_type");
    assertThat(indexDef("ix_purge_run_started")).contains("started_at");
  }

  @Test
  @DisplayName(
      "T-BC10-I02 records of the current month and of the next two months are stored in three different monthly partitions, none of them the default one; a record of 1999 lands in activity_record_default")
  void monthlyPartitions() {
    Instant now = Instant.now();
    List<String> partitions = new ArrayList<>();
    List<UUID> ids = new ArrayList<>();
    for (int ahead = 0; ahead <= 2; ahead++) {
      UUID id = insertRecord("JOB_VIEWED", midMonth(now, ahead));
      ids.add(id);
      partitions.add(partitionOf(id));
    }
    UUID old = insertRecord("JOB_VIEWED", utc(1999, 5, 5));
    ids.add(old);

    assertThat(partitions).doesNotContain("activity_record_default").doesNotHaveDuplicates();
    assertThat(partitionOf(old)).isEqualTo("activity_record_default");

    ids.forEach(id ->
        jdbc.sql("DELETE FROM activity_tracking.activity_record WHERE id = :id")
            .param("id", id)
            .update());
  }

  @Test
  @DisplayName(
      "T-BC10-I02 a query by activity_type and occurred_at can use the index (index scan with sequential scans disabled)")
  void typeTimeQueryUsesAnIndex() {
    Instant now = Instant.now();
    UUID id = insertRecord("JOB_SAVED", midMonth(now, 1));

    String plan =
        tx.execute(status -> {
          jdbc.sql("SET LOCAL enable_seqscan = off").update();
          return String.join(
              "\n",
              jdbc.sql(
                      "EXPLAIN SELECT count(*) FROM activity_tracking.activity_record WHERE"
                          + " activity_type = 'JOB_SAVED' AND occurred_at >= :from AND"
                          + " occurred_at < :to")
                  .param("from", java.sql.Timestamp.from(midMonth(now, 1).minusSeconds(86400)))
                  .param("to", java.sql.Timestamp.from(midMonth(now, 1).plusSeconds(86400)))
                  .query(String.class)
                  .list());
        });

    assertThat(plan).containsIgnoringCase("Index");
    assertThat(plan).doesNotContain("Seq Scan");
    jdbc.sql("DELETE FROM activity_tracking.activity_record WHERE id = :id")
        .param("id", id)
        .update();
  }

  @Test
  @DisplayName(
      "T-BC10-I03 INV-BC10-05 uq_activity_source: a second row with the same (source_event_id, occurred_at) is rejected by the database; the same source event id at another time is a different key")
  void sourceEventIsUnique() {
    UUID source = UUID.randomUUID();
    Instant at = utc(2040, 6, 1);
    insertWithSource(source, at);

    assertThatThrownBy(() -> insertWithSource(source, at))
        .isInstanceOf(DataIntegrityViolationException.class);
    insertWithSource(source, at.plusSeconds(1));

    assertThat(
            count(
                "SELECT count(*) FROM activity_tracking.activity_record WHERE source_event_id = ?",
                source))
        .isEqualTo(2);
    jdbc.sql("DELETE FROM activity_tracking.activity_record WHERE source_event_id = :s")
        .param("s", source)
        .update();
  }

  private void insertWithSource(UUID source, Instant at) {
    jdbc.sql(
            "INSERT INTO activity_tracking.activity_record (id, actor_type, activity_type,"
                + " occurred_at, source_event_id, recorded_at) VALUES (:id, 'SYSTEM',"
                + " 'PARTNER_ONBOARDED', :occ, :src, :occ)")
        .param("id", UUID.randomUUID())
        .param("occ", java.sql.Timestamp.from(at))
        .param("src", source)
        .update();
  }
}
