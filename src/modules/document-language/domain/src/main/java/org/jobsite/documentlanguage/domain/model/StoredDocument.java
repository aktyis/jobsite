package org.jobsite.documentlanguage.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/**
 * Metadata of one stored file (package §5.2, table {@code document}). State machine {@code STORED
 * -> DELETED}; {@code deletedAt} is the tombstone. The original file name is kept only for owner
 * modules and is erased by a purge (INV-BC03-07); it never appears in {@link #toString()}.
 */
public final class StoredDocument extends AggregateRoot<DocumentId> {

  private static final Pattern SHA256 = Pattern.compile("^[0-9a-f]{64}$");
  private static final int MAX_FILENAME = 255;

  private final OwnerRef owner;
  private final DocumentPurpose purpose;
  private String originalFilename;
  private final String contentType;
  private final long sizeBytes;
  private final String sha256;
  private final StorageKey storageKey;
  private final Instant uploadedAt;
  private Instant deletedAt;

  private StoredDocument(
      DocumentId id,
      OwnerRef owner,
      DocumentPurpose purpose,
      String originalFilename,
      String contentType,
      long sizeBytes,
      String sha256,
      StorageKey storageKey,
      Instant uploadedAt,
      Instant deletedAt) {
    super(id);
    this.owner = Objects.requireNonNull(owner, "owner");
    this.purpose = Objects.requireNonNull(purpose, "purpose");
    this.originalFilename = truncate(originalFilename);
    this.contentType = Objects.requireNonNull(contentType, "contentType");
    if (sizeBytes <= 0) {
      throw new IllegalArgumentException("sizeBytes must be positive");
    }
    this.sizeBytes = sizeBytes;
    if (sha256 == null || !SHA256.matcher(sha256).matches()) {
      throw new IllegalArgumentException("sha256 must be 64 lower-case hex characters");
    }
    this.sha256 = sha256;
    this.storageKey = Objects.requireNonNull(storageKey, "storageKey");
    this.uploadedAt = Objects.requireNonNull(uploadedAt, "uploadedAt");
    this.deletedAt = deletedAt;
  }

  /** A newly stored document (called after the blob put succeeded, INV-BC03-03). */
  public static StoredDocument stored(
      DocumentId id,
      OwnerRef owner,
      DocumentPurpose purpose,
      String originalFilename,
      String detectedContentType,
      long sizeBytes,
      String sha256,
      StorageKey storageKey,
      Instant uploadedAt) {
    return new StoredDocument(
        id,
        owner,
        purpose,
        originalFilename,
        detectedContentType,
        sizeBytes,
        sha256,
        storageKey,
        uploadedAt,
        null);
  }

  /** Rehydrates a row (persistence only). */
  public static StoredDocument rehydrate(
      DocumentId id,
      OwnerRef owner,
      DocumentPurpose purpose,
      String originalFilename,
      String contentType,
      long sizeBytes,
      String sha256,
      StorageKey storageKey,
      Instant uploadedAt,
      Instant deletedAt) {
    return new StoredDocument(
        id,
        owner,
        purpose,
        originalFilename,
        contentType,
        sizeBytes,
        sha256,
        storageKey,
        uploadedAt,
        deletedAt);
  }

  /** INV-BC03-04: a deleted document cannot be signed, served, read or extracted. */
  public Result<StoredDocument> ensureReadable() {
    return isDeleted() ? Result.failure(DocumentLanguageErrors.notFound()) : Result.success(this);
  }

  /** Marks the document deleted at {@code now}; a second call keeps the first time (idempotent). */
  public void markDeleted(Instant now) {
    Objects.requireNonNull(now, "now");
    if (deletedAt == null) {
      deletedAt = now;
    }
  }

  /** Purge (INV-BC03-07): deleted and the file name erased. */
  public void markPurged(Instant now) {
    markDeleted(now);
    originalFilename = null;
  }

  /** {@code COMPANY_LOGO} and {@code COMPANY_IMAGE} are publicly readable (INV-BC03-05). */
  public boolean isPublic() {
    return purpose == DocumentPurpose.COMPANY_LOGO || purpose == DocumentPurpose.COMPANY_IMAGE;
  }

  public boolean isDeleted() {
    return deletedAt != null;
  }

  public OwnerRef owner() {
    return owner;
  }

  public DocumentPurpose purpose() {
    return purpose;
  }

  public String originalFilename() {
    return originalFilename;
  }

  public String contentType() {
    return contentType;
  }

  public long sizeBytes() {
    return sizeBytes;
  }

  public String sha256() {
    return sha256;
  }

  public StorageKey storageKey() {
    return storageKey;
  }

  public Instant uploadedAt() {
    return uploadedAt;
  }

  public Instant deletedAt() {
    return deletedAt;
  }

  private static String truncate(String filename) {
    if (filename == null || filename.length() <= MAX_FILENAME) {
      return filename;
    }
    return filename.substring(0, MAX_FILENAME);
  }
}
