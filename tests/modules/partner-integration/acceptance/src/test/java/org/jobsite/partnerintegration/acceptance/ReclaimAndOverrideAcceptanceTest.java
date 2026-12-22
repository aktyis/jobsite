package org.jobsite.partnerintegration.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.ADMIN_ACTOR;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.csv;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.row;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.partnerintegration.acceptance.support.LogCapture;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.Partner;
import org.jobsite.partnerintegration.application.command.ImportRunSummary;
import org.jobsite.partnerintegration.application.query.ImportRunView;
import org.jobsite.partnerintegration.domain.model.ImportRun;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 (SAGA) — stuck-run reclaim SAGA-PI-1 (AC-18, T-SAGA-PartnerJobIngest-06) and the ADMIN
 * {@code ignoreUnchangedHash} re-import (AC-17, Q-SAGA-06).
 */
@Tag("BC-08")
class ReclaimAndOverrideAcceptanceTest {

  private final PartnerIntegrationHarness h = new PartnerIntegrationHarness();

  private static final byte[] THREE =
      csv(row("R-1", "Accountant"), row("R-2", "Driver"), row("R-3", "Nurse"));

  private static void assertCompleted(
      ImportRunView v, int total, int accepted, int rejected, int unchanged) {
    assertThat(String.valueOf(v.status())).isEqualTo("COMPLETED");
    assertThat(v.totalRows()).as("total").isEqualTo(total);
    assertThat(v.accepted()).as("accepted").isEqualTo(accepted);
    assertThat(v.rejected()).as("rejected").isEqualTo(rejected);
    assertThat(v.unchanged()).as("unchanged").isEqualTo(unchanged);
  }

  @Test
  @DisplayName(
      "T-BC08-A15 AC-BC08-17 a file already imported once (3 rows, hashes stored); ADMIN ImportPartnerFile(ignoreUnchangedHash=true) + worker: run flag true, 3 new #35, unchanged 0; the hashes are still stored, so the next normal run is all unchanged")
  void adminOverride() {
    Partner p = h.givenImportReady();
    assertCompleted(h.importAndProcess(p, THREE), 3, 3, 0, 0);

    ImportRunSummary s = h.givenQueued(p, ADMIN_ACTOR, THREE, true);
    h.worker.processNext();

    ImportRunView override = h.run(p, s.importRunId());
    assertThat(override.ignoreUnchangedHash()).isTrue();
    assertCompleted(override, 3, 3, 0, 0);
    assertThat(h.importedRefs(p.id())).containsExactly("R-1", "R-2", "R-3", "R-1", "R-2", "R-3");
    assertThat(h.refs.count(p.id())).isEqualTo(3);
    assertThat(h.refs.entry(p.id(), "R-1").orElseThrow().hash()).matches("[0-9a-f]{64}");

    assertCompleted(h.importAndProcess(p, THREE), 3, 0, 0, 3);
    assertThat(h.imported(p.id())).hasSize(6);
  }

  @Test
  @DisplayName(
      "AC-BC08-17 G-XQ-40 with ignoreUnchangedHash=true a changed row is still published once and its new hash is stored (the hash is written, not only skipped)")
  void overrideStoresNewHash() {
    Partner p = h.givenImportReady();
    h.importAndProcess(p, csv(row("R-1", "Accountant")));
    String before = h.refs.entry(p.id(), "R-1").orElseThrow().hash();

    ImportRunSummary s = h.givenQueued(p, ADMIN_ACTOR, csv(row("R-1", "Chief Accountant")), true);
    h.worker.processNext();

    assertCompleted(h.run(p, s.importRunId()), 1, 1, 0, 0);
    assertThat(h.refs.entry(p.id(), "R-1").orElseThrow().hash()).isNotEqualTo(before);
    assertCompleted(h.importAndProcess(p, csv(row("R-1", "Chief Accountant"))), 1, 0, 0, 1);
  }

  @Test
  @DisplayName(
      "T-BC08-A17 T-SAGA-PartnerJobIngest-06 AC-BC08-18 SAGA-PI-1 run RUNNING since now-31min with rows 1-2 already published (hashes stored); another partner's run RUNNING since now-5min: processNext reclaims the stale run with exactly one WARN naming it, reclaimCount 1; rows 1-2 unchanged, rows 3-4 published; COMPLETED; the 5-minute run is not touched")
  void reclaimStuckRun() {
    Partner p = h.givenImportReady();
    Partner other = h.givenImportReady("https://other-jobs.ps");
    h.importAndProcess(p, csv(row("R-1", "Accountant"), row("R-2", "Driver")));
    assertThat(h.importedRefs(p.id())).containsExactly("R-1", "R-2");

    byte[] four =
        csv(
            row("R-1", "Accountant"),
            row("R-2", "Driver"),
            row("R-3", "Nurse"),
            row("R-4", "Teacher"));
    UUID stuck = h.givenQueued(p, p.actor(), four, false).importRunId();
    UUID fresh = h.givenQueued(other, other.actor(), csv(row("Q-1", "Cook")), false).importRunId();
    Instant crashAt = h.clock.instant();
    h.runs.simulateCrashedClaim(stuck, crashAt);
    h.clock.advance(Duration.ofMinutes(26));
    Instant freshStartedAt = h.clock.instant();
    h.runs.simulateCrashedClaim(fresh, freshStartedAt);
    h.clock.advance(Duration.ofMinutes(5));
    Instant reclaimAt = h.clock.instant();

    List<LogCapture.Line> warnings;
    try (LogCapture logs = new LogCapture()) {
      h.worker.processNext();
      h.worker.processNext();
      warnings = logs.lines().stream().filter(l -> l.level().equals("WARN")).toList();
    }

    assertThat(warnings).hasSize(1);
    assertThat(warnings.get(0).message()).contains("reclaimed").contains(stuck.toString());
    ImportRunView v = h.run(p, stuck);
    assertCompleted(v, 4, 2, 0, 2);
    assertThat(v.rowErrors()).isEmpty();
    ImportRun reclaimed = h.runs.get(stuck);
    assertThat(reclaimed.reclaimCount()).isEqualTo(1);
    assertThat(reclaimed.startedAt()).isEqualTo(reclaimAt);
    assertThat(h.importedRefs(p.id())).containsExactly("R-1", "R-2", "R-3", "R-4");

    ImportRun untouched = h.runs.get(fresh);
    assertThat(String.valueOf(untouched.status())).isEqualTo("RUNNING");
    assertThat(untouched.startedAt()).isEqualTo(freshStartedAt);
    assertThat(untouched.reclaimCount()).isZero();
    assertThat(h.imported(other.id())).isEmpty();
  }

  @Test
  @DisplayName(
      "SAGA-PI-1 Q-SAGA-06 a reclaimed run keeps its ignoreUnchangedHash flag: rows already published are published again after the reclaim")
  void reclaimKeepsFlag() {
    Partner p = h.givenImportReady();
    h.importAndProcess(p, THREE);
    UUID run = h.givenQueued(p, ADMIN_ACTOR, THREE, true).importRunId();
    h.runs.simulateCrashedClaim(run, h.clock.instant());
    h.clock.advance(Duration.ofMinutes(31));

    h.worker.processNext();

    assertCompleted(h.run(p, run), 3, 3, 0, 0);
    assertThat(h.imported(p.id())).hasSize(6);
    assertThat(h.runs.get(run).reclaimCount()).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "SAGA-PI-1 a run RUNNING for exactly stuck-after (30 min) is not reclaimed yet; no WARN")
  void notStaleYet() {
    Partner p = h.givenImportReady();
    UUID run = h.givenQueued(p, p.actor(), THREE, false).importRunId();
    h.runs.simulateCrashedClaim(run, h.clock.instant());
    h.clock.advance(Duration.ofMinutes(30));

    try (LogCapture logs = new LogCapture()) {
      h.worker.processNext();
      assertThat(logs.lines()).noneMatch(l -> l.level().equals("WARN"));
    }

    assertThat(String.valueOf(h.runs.get(run).status())).isEqualTo("RUNNING");
    assertThat(h.runs.get(run).reclaimCount()).isZero();
    assertThat(h.imported(p.id())).isEmpty();
  }
}
