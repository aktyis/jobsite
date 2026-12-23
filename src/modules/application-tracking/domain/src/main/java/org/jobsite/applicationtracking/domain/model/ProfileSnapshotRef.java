package org.jobsite.applicationtracking.domain.model;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/**
 * Reference to the profile snapshot taken at submission. All components are {@code null} after a
 * purge (INV-BC13-11); no validation here so that rows written by other means can be read.
 */
public record ProfileSnapshotRef(UUID snapshotId, DocumentId resumeDocumentId, Instant capturedAt) {

  /** The reference of a purged application. */
  public static ProfileSnapshotRef cleared() {
    return new ProfileSnapshotRef(null, null, null);
  }
}
