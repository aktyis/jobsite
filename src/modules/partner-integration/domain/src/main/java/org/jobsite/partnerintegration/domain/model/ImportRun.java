package org.jobsite.partnerintegration.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** An import run as stored, without its file content (package §11 {@code import_run}). */
public record ImportRun(
    UUID id,
    PartnerId partnerId,
    UserAccountId startedBy,
    String fileName,
    ImportRunStatus status,
    boolean ignoreUnchangedHash,
    int reclaimCount,
    Instant queuedAt,
    Instant startedAt,
    Instant finishedAt,
    int totalRows,
    int accepted,
    int rejected,
    int unchanged,
    List<RowError> rowErrors) {

  /** A new QUEUED run. */
  public static ImportRun queued(
      UUID id,
      PartnerId partnerId,
      UserAccountId startedBy,
      String fileName,
      boolean ignoreUnchangedHash,
      int totalRows,
      Instant now) {
    return new ImportRun(
        id,
        partnerId,
        startedBy,
        fileName,
        ImportRunStatus.QUEUED,
        ignoreUnchangedHash,
        0,
        now,
        null,
        null,
        totalRows,
        0,
        0,
        0,
        List.of());
  }
}
