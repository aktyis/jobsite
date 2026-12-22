package org.jobsite.partnerintegration.acceptance.support;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.partnerintegration.domain.model.ClaimedImportRun;
import org.jobsite.partnerintegration.domain.model.ImportRun;
import org.jobsite.partnerintegration.domain.model.ImportRunStatus;
import org.jobsite.partnerintegration.domain.model.RowError;
import org.jobsite.partnerintegration.domain.repository.ImportRunRepository;

/**
 * Fake {@link ImportRunRepository} with the claim semantics of package §7 {@code ImportRunWorker}
 * and slice plan S6/S7 on the injected clock:
 *
 * <ol>
 *   <li>reclaim first (SAGA-PI-1): the RUNNING run with the oldest {@code startedAt} that is older
 *       than {@code now - stuckAfter}: row errors deleted, counts reset, {@code reclaimCount + 1},
 *       {@code startedAt = now}; returned with {@code reclaimed = true};
 *   <li>else the oldest QUEUED run (queuedAt, then creation order) of a partner without a RUNNING
 *       run ({@code uq_import_run_one_running}, Q-BC08-P09) becomes RUNNING, {@code startedAt =
 *       now}.
 * </ol>
 *
 * Row errors are unique per {@code (row, code)} (package §11 PK). {@code complete}/{@code fail}
 * clear the file content. Not rolled back by a failed send.
 */
public final class InMemoryImportRunRepository implements ImportRunRepository {

  private static final class Row {
    final UUID id;
    final PartnerId partnerId;
    final UserAccountId startedBy;
    final String fileName;
    final boolean ignoreUnchangedHash;
    final Instant queuedAt;
    final long seq;
    byte[] content;
    ImportRunStatus status;
    int reclaimCount;
    Instant startedAt;
    Instant finishedAt;
    int totalRows;
    int accepted;
    int rejected;
    int unchanged;
    final List<RowError> errors = new ArrayList<>();

    Row(ImportRun run, byte[] content, long seq) {
      this.id = run.id();
      this.partnerId = run.partnerId();
      this.startedBy = run.startedBy();
      this.fileName = run.fileName();
      this.ignoreUnchangedHash = run.ignoreUnchangedHash();
      this.queuedAt = run.queuedAt();
      this.seq = seq;
      this.content = content == null ? null : content.clone();
      this.status = run.status();
      this.reclaimCount = run.reclaimCount();
      this.startedAt = run.startedAt();
      this.finishedAt = run.finishedAt();
      this.totalRows = run.totalRows();
      this.accepted = run.accepted();
      this.rejected = run.rejected();
      this.unchanged = run.unchanged();
      this.errors.addAll(run.rowErrors() == null ? List.of() : run.rowErrors());
    }

    ImportRun snapshot() {
      return new ImportRun(
          id,
          partnerId,
          startedBy,
          fileName,
          status,
          ignoreUnchangedHash,
          reclaimCount,
          queuedAt,
          startedAt,
          finishedAt,
          totalRows,
          accepted,
          rejected,
          unchanged,
          errors.stream().sorted(Comparator.comparingInt(RowError::rowNumber)).toList());
    }

    ClaimedImportRun claimed(boolean reclaimed) {
      return new ClaimedImportRun(
          id,
          partnerId,
          fileName,
          content == null ? null : content.clone(),
          ignoreUnchangedHash,
          reclaimed);
    }
  }

  private final Map<UUID, Row> rows = new LinkedHashMap<>();
  private long seq;

  @Override
  public synchronized void create(ImportRun run, byte[] fileContent) {
    if (rows.containsKey(run.id())) {
      throw new IllegalStateException("import_run primary key: " + run.id());
    }
    rows.put(run.id(), new Row(run, fileContent, seq++));
  }

  @Override
  public synchronized Optional<ImportRun> find(PartnerId partnerId, UUID runId) {
    Row r = rows.get(runId);
    return r == null || !r.partnerId.equals(partnerId)
        ? Optional.empty()
        : Optional.of(r.snapshot());
  }

  @Override
  public synchronized Optional<ClaimedImportRun> claimNext(Instant now, Duration stuckAfter) {
    Instant staleBefore = now.minus(stuckAfter);
    Optional<Row> stale =
        rows.values().stream()
            .filter(r -> r.status == ImportRunStatus.RUNNING)
            .filter(r -> r.startedAt != null && r.startedAt.isBefore(staleBefore))
            .min(Comparator.comparing((Row r) -> r.startedAt).thenComparingLong(r -> r.seq));
    if (stale.isPresent()) {
      Row r = stale.get();
      r.errors.clear();
      r.accepted = 0;
      r.rejected = 0;
      r.unchanged = 0;
      r.reclaimCount++;
      r.startedAt = now;
      return Optional.of(r.claimed(true));
    }
    Optional<Row> queued =
        rows.values().stream()
            .filter(r -> r.status == ImportRunStatus.QUEUED)
            .filter(r ->
                rows.values().stream()
                    .noneMatch(o ->
                        o.partnerId.equals(r.partnerId) && o.status == ImportRunStatus.RUNNING))
            .min(Comparator.comparing((Row r) -> r.queuedAt).thenComparingLong(r -> r.seq));
    if (queued.isPresent()) {
      Row r = queued.get();
      r.status = ImportRunStatus.RUNNING;
      r.startedAt = now;
      return Optional.of(r.claimed(false));
    }
    return Optional.empty();
  }

  @Override
  public synchronized void recordRowError(UUID runId, RowError error) {
    Row r = row(runId);
    r.errors.removeIf(e -> e.rowNumber() == error.rowNumber() && e.code().equals(error.code()));
    r.errors.add(error);
  }

  @Override
  public synchronized void complete(
      UUID runId, int totalRows, int accepted, int rejected, int unchanged, Instant finishedAt) {
    Row r = row(runId);
    r.status = ImportRunStatus.COMPLETED;
    r.totalRows = totalRows;
    r.accepted = accepted;
    r.rejected = rejected;
    r.unchanged = unchanged;
    r.finishedAt = finishedAt;
    r.content = null;
  }

  @Override
  public synchronized void fail(UUID runId, Instant finishedAt) {
    Row r = row(runId);
    r.status = ImportRunStatus.FAILED;
    r.finishedAt = finishedAt;
    r.content = null;
  }

  private Row row(UUID runId) {
    Row r = rows.get(runId);
    if (r == null) {
      throw new IllegalStateException("no import_run " + runId);
    }
    return r;
  }

  // ------------------------------------------------------------------ test helpers

  /**
   * Simulates a worker that claimed the run at {@code startedAt} and then crashed (T-BC08-A17): the
   * run is RUNNING, nothing else changes.
   */
  public synchronized void simulateCrashedClaim(UUID runId, Instant startedAt) {
    Row r = row(runId);
    r.status = ImportRunStatus.RUNNING;
    r.startedAt = startedAt;
  }

  public synchronized ImportRun get(UUID runId) {
    return row(runId).snapshot();
  }

  public synchronized byte[] content(UUID runId) {
    byte[] c = row(runId).content;
    return c == null ? null : c.clone();
  }

  public synchronized int count() {
    return rows.size();
  }

  public synchronized List<ImportRun> runsOf(PartnerId partnerId) {
    return rows.values().stream()
        .filter(r -> r.partnerId.equals(partnerId))
        .map(Row::snapshot)
        .toList();
  }
}
