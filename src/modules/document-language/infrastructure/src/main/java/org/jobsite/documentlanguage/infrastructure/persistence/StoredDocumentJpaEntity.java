package org.jobsite.documentlanguage.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Row of {@code document_language.document} (package §11). */
@Entity(name = "DocumentLanguageStoredDocument")
@Table(schema = "document_language", name = "document")
public class StoredDocumentJpaEntity {

  @Id
  @Column(name = "document_id")
  private UUID documentId;

  @Column(name = "owner_type", nullable = false, length = 16)
  private String ownerType;

  @Column(name = "owner_id", nullable = false)
  private UUID ownerId;

  @Column(name = "purpose", nullable = false, length = 32)
  private String purpose;

  @Column(name = "original_filename", length = 255)
  private String originalFilename;

  @Column(name = "content_type", nullable = false, length = 100)
  private String contentType;

  @Column(name = "size_bytes", nullable = false)
  private long sizeBytes;

  @Column(name = "sha256", nullable = false, length = 64, columnDefinition = "char(64)")
  private String sha256;

  @Column(name = "storage_key", nullable = false, length = 512)
  private String storageKey;

  @Column(name = "uploaded_at", nullable = false)
  private Instant uploadedAt;

  @Column(name = "deleted_at")
  private Instant deletedAt;

  protected StoredDocumentJpaEntity() {}

  StoredDocumentJpaEntity(UUID documentId) {
    this.documentId = documentId;
  }

  UUID getDocumentId() {
    return documentId;
  }

  String getOwnerType() {
    return ownerType;
  }

  void setOwnerType(String ownerType) {
    this.ownerType = ownerType;
  }

  UUID getOwnerId() {
    return ownerId;
  }

  void setOwnerId(UUID ownerId) {
    this.ownerId = ownerId;
  }

  String getPurpose() {
    return purpose;
  }

  void setPurpose(String purpose) {
    this.purpose = purpose;
  }

  String getOriginalFilename() {
    return originalFilename;
  }

  void setOriginalFilename(String originalFilename) {
    this.originalFilename = originalFilename;
  }

  String getContentType() {
    return contentType;
  }

  void setContentType(String contentType) {
    this.contentType = contentType;
  }

  long getSizeBytes() {
    return sizeBytes;
  }

  void setSizeBytes(long sizeBytes) {
    this.sizeBytes = sizeBytes;
  }

  String getSha256() {
    return sha256;
  }

  void setSha256(String sha256) {
    this.sha256 = sha256;
  }

  String getStorageKey() {
    return storageKey;
  }

  void setStorageKey(String storageKey) {
    this.storageKey = storageKey;
  }

  Instant getUploadedAt() {
    return uploadedAt;
  }

  void setUploadedAt(Instant uploadedAt) {
    this.uploadedAt = uploadedAt;
  }

  Instant getDeletedAt() {
    return deletedAt;
  }

  void setDeletedAt(Instant deletedAt) {
    this.deletedAt = deletedAt;
  }
}
