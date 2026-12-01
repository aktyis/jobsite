package org.jobsite.documentlanguage.contracts.api;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/** File storage of BC-03 (§9.3). Callers authorize readers themselves. */
public interface DocumentStore {

  /** Stores a file after content-type and size checks against {@link #uploadPolicy}. */
  Result<StoredDocumentView> store(StoreDocumentRequest request);

  /** A stored document; empty if unknown or deleted. */
  Optional<StoredDocumentView> find(DocumentId id);

  /** A time-limited download URL; the caller has already authorized the reader. */
  Result<SignedUrlView> signedUrl(DocumentId id, Duration ttl);

  /** A stable public URL; {@code COMPANY_LOGO} / {@code COMPANY_IMAGE} only (XR-18). */
  Result<URI> publicUrl(DocumentId id);

  /** Deletes a document; idempotent. */
  Result<Void> delete(DocumentId id);

  /** Upload limits per purpose; the single source (G-XQ-21). */
  UploadPolicyView uploadPolicy(DocumentPurpose purpose);
}
