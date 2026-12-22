package org.jobsite.partnerintegration.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.partnerintegration.integration.support.PartnerIntegrationIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 (SAGA-PI-1) on PostgreSQL: the claim SQL reclaims a stale RUNNING run, leaves a fresh
 * RUNNING run alone and never starts a second run of a partner that has one RUNNING (slice plan S7
 * "level-I reclaim case", Q-BC08-P09). The level-A twin is T-BC08-A17.
 */
class ReclaimIT extends PartnerIntegrationIntegrationTest {

  private static final String INSERT_RUNNING =
      "INSERT INTO partner_integration.import_run (id, partner_id, started_by, file_name,"
          + " file_content, status, ignore_unchanged_hash, reclaim_count, queued_at, started_at,"
          + " total_rows) VALUES (?, ?, ?, 'jobs.csv', ?, 'RUNNING', false, 0, ?, ?, ?)";

  private UUID insertRunning(Partner p, byte[] content, Instant startedAt, int rows) {
    UUID id = UUID.randomUUID();
    jdbc.sql(INSERT_RUNNING)
        .param(1, id)
        .param(2, p.id().value())
        .param(3, p.user().value())
        .param(4, content)
        .param(5, Timestamp.from(startedAt.minus(Duration.ofMinutes(1))))
        .param(6, Timestamp.from(startedAt))
        .param(7, rows)
        .update();
    return id;
  }

  @Test
  @DisplayName(
      "T-SAGA-PartnerJobIngest-06 AC-BC08-18 SAGA-PI-1 (level I) a run RUNNING since now-31min with rows 1-2 already published is reclaimed: old row errors deleted, reclaim_count 1, rows 1-2 unchanged, rows 3-4 published, COMPLETED, file_content cleared; another partner's run RUNNING since now-5min keeps status, started_at and reclaim_count, and that partner's QUEUED run is not started")
  void reclaimsOnlyTheStaleRun() throws Exception {
    Partner a = importReady();
    Partner b = importReady();
    String r1 = "IT-" + tag();
    String r2 = "IT-" + tag();
    String r3 = "IT-" + tag();
    String r4 = "IT-" + tag();
    processUntilDone(queue(a, csv(row(r1, "Accountant"), row(r2, "Driver"))));
    Instant now = clock.instant();
    UUID stale =
        insertRunning(
            a,
            csv(row(r1, "Accountant"), row(r2, "Driver"), row(r3, "Nurse"), row(r4, "Teacher")),
            now.minus(Duration.ofMinutes(31)),
            4);
    jdbc.sql(
            "INSERT INTO partner_integration.import_row_error (import_run_id, row_number, code,"
                + " field, message) VALUES (?, 3, 'PARTNER_INTEGRATION_ROW_FAILED', NULL, 'lost')")
        .param(1, stale)
        .update();
    Instant freshStart = now.minus(Duration.ofMinutes(5));
    UUID fresh = insertRunning(b, csv(row("IT-" + tag(), "Cook")), freshStart, 1);
    UUID waiting = queue(b, csv(row("IT-" + tag(), "Baker")));

    worker.processNext();
    worker.processNext();

    assertThat(runColumn(stale, "status")).isEqualTo("COMPLETED");
    assertThat(runColumn(stale, "reclaim_count")).isEqualTo(1);
    assertThat(runColumn(stale, "accepted")).isEqualTo(2);
    assertThat(runColumn(stale, "unchanged")).isEqualTo(2);
    assertThat(runColumn(stale, "rejected")).isEqualTo(0);
    assertThat(runColumn(stale, "file_content")).isNull();
    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.import_row_error WHERE import_run_id = ?",
                stale))
        .isZero();
    assertThat(importedPayload(a.id(), r3)).isNotNull();
    assertThat(importedPayload(a.id(), r4)).isNotNull();
    assertThat(outboxCount("JobImportedFromPartner", a.id())).isEqualTo(4);

    assertThat(runColumn(fresh, "status")).isEqualTo("RUNNING");
    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.import_run WHERE id = ? AND started_at = ?",
                fresh,
                Timestamp.from(freshStart)))
        .isOne();
    assertThat(runColumn(fresh, "reclaim_count")).isEqualTo(0);
    assertThat(runColumn(waiting, "status")).isEqualTo("QUEUED");
    assertThat(outboxCount("JobImportedFromPartner", b.id())).isZero();
  }
}
