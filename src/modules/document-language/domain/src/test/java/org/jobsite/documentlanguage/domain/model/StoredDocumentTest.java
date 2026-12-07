package org.jobsite.documentlanguage.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("BC-03")
class StoredDocumentTest {

  private static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");
  private static final Instant T1 = T0.plusSeconds(60);
  private static final DocumentId ID =
      new DocumentId(UUID.fromString("00000000-0000-4000-a000-000000000002"));
  private static final OwnerRef OWNER =
      new OwnerRef(OwnerType.JOB_SEEKER, UUID.fromString("00000000-0000-4000-a000-000000000001"));
  private static final String SHA = "0123456789abcdef".repeat(4);

  private static StoredDocument doc(DocumentPurpose purpose, String filename) {
    return StoredDocument.stored(
        ID, OWNER, purpose, filename, "application/pdf", 42, SHA, new StorageKey("k/1/2"), T0);
  }

  @Test
  @DisplayName("T-BC03-U05 a deleted document is not readable: ensureReadable gives NOT_FOUND")
  void deletedNotReadable() {
    StoredDocument d = doc(DocumentPurpose.CV, "cv.pdf");
    assertThat(d.ensureReadable().value()).isSameAs(d);

    d.markDeleted(T0);

    Result<StoredDocument> r = d.ensureReadable();
    assertThat(r.error().code()).isEqualTo(DocumentLanguageErrors.NOT_FOUND);
    assertThat(r.error().kind()).isEqualTo(ErrorKind.NOT_FOUND);
    assertThat(d.isDeleted()).isTrue();
    assertThat(d.originalFilename()).isEqualTo("cv.pdf");
  }

  @Test
  @DisplayName("markDeleted is idempotent: the first deletion time is kept")
  void markDeletedIdempotent() {
    StoredDocument d = doc(DocumentPurpose.CV, "cv.pdf");
    d.markDeleted(T0);
    d.markDeleted(T1);
    assertThat(d.deletedAt()).isEqualTo(T0);
  }

  @Test
  @DisplayName("INV-BC03-07 markPurged deletes and erases the file name")
  void purge() {
    StoredDocument d = doc(DocumentPurpose.CV, "cv-ahmad.pdf");
    d.markPurged(T1);
    assertThat(d.deletedAt()).isEqualTo(T1);
    assertThat(d.originalFilename()).isNull();
    assertThat(d.toString()).doesNotContain("cv-ahmad");
  }

  @ParameterizedTest
  @EnumSource(DocumentPurpose.class)
  @DisplayName("isPublic only for COMPANY_LOGO and COMPANY_IMAGE")
  void isPublic(DocumentPurpose p) {
    assertThat(doc(p, "f").isPublic())
        .isEqualTo(p == DocumentPurpose.COMPANY_LOGO || p == DocumentPurpose.COMPANY_IMAGE);
  }

  @Test
  @DisplayName("rehydrate keeps every field; long file names are cut to 255 characters")
  void rehydrate() {
    StoredDocument d =
        StoredDocument.rehydrate(
            ID,
            OWNER,
            DocumentPurpose.CV,
            "x".repeat(300),
            "text/plain",
            7,
            SHA,
            new StorageKey("k"),
            T0,
            T1);
    assertThat(d.id()).isEqualTo(ID);
    assertThat(d.owner()).isEqualTo(OWNER);
    assertThat(d.purpose()).isEqualTo(DocumentPurpose.CV);
    assertThat(d.originalFilename()).hasSize(255);
    assertThat(d.contentType()).isEqualTo("text/plain");
    assertThat(d.sizeBytes()).isEqualTo(7);
    assertThat(d.sha256()).isEqualTo(SHA);
    assertThat(d.storageKey()).isEqualTo(new StorageKey("k"));
    assertThat(d.uploadedAt()).isEqualTo(T0);
    assertThat(d.deletedAt()).isEqualTo(T1);
  }

  @Test
  @DisplayName("invalid metadata is a bug: non-positive size or a bad sha256 throw")
  void invariants() {
    assertThatThrownBy(() ->
            StoredDocument.stored(
                ID, OWNER, DocumentPurpose.CV, "f", "t", 0, SHA, new StorageKey("k"), T0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            StoredDocument.stored(
                ID, OWNER, DocumentPurpose.CV, "f", "t", 1, "XYZ", new StorageKey("k"), T0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new StorageKey(" ")).isInstanceOf(IllegalArgumentException.class);
  }
}
