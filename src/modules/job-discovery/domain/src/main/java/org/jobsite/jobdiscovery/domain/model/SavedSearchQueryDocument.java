package org.jobsite.jobdiscovery.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** What the percolator index stores for a saved search. */
public record SavedSearchQueryDocument(
    SavedSearchId savedSearchId,
    JobSeekerId ownerId,
    boolean alertEnabled,
    boolean alertsSuspended,
    IndexQuerySpec query) {

  public SavedSearchQueryDocument {
    Objects.requireNonNull(savedSearchId, "savedSearchId");
    Objects.requireNonNull(ownerId, "ownerId");
    Objects.requireNonNull(query, "query");
  }

  /**
   * A stable digest of the stored content: the reconciler writes a document only when it differs.
   */
  public String fingerprint() {
    try {
      byte[] d =
          java.security.MessageDigest.getInstance("SHA-256")
              .digest(toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
      return java.util.HexFormat.of().formatHex(d);
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
