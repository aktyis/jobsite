package org.jobsite.partnerintegration.domain.repository;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.domain.model.ClaimedImportRun;
import org.jobsite.partnerintegration.domain.model.ImportRun;
import org.jobsite.partnerintegration.domain.model.RowError;

/** Persistence of import runs (slice plan S5-S7). */
public interface ImportRunRepository {

  void create(ImportRun run, byte[] fileContent);

  Optional<ImportRun> find(PartnerId partnerId, UUID runId);

  /**
   * Reclaim first (SAGA-PI-1): the oldest RUNNING run with {@code startedAt < now - stuckAfter} has
   * its row errors and counts reset, {@code reclaimCount + 1} and {@code startedAt = now}. Else the
   * oldest QUEUED run of a partner without a RUNNING run becomes RUNNING.
   */
  Optional<ClaimedImportRun> claimNext(Instant now, Duration stuckAfter);

  void recordRowError(UUID runId, RowError error);

  /** COMPLETED with the counts; clears the file content. */
  void complete(
      UUID runId, int totalRows, int accepted, int rejected, int unchanged, Instant finishedAt);

  /** FAILED; clears the file content. */
  void fail(UUID runId, Instant finishedAt);
}
