package org.jobsite.documentlanguage.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.model.DocumentPurpose;
import org.jobsite.documentlanguage.domain.model.OwnerRef;
import org.jobsite.documentlanguage.domain.model.OwnerType;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-03")
class StorageKeyFactoryTest {

  private static final UUID OWNER = UUID.fromString("00000000-0000-4000-a000-000000000001");
  private static final DocumentId ID =
      new DocumentId(UUID.fromString("00000000-0000-4000-a000-000000000002"));

  @Test
  @DisplayName("T-BC03-U07 key is {ownerType}/{ownerId}/{documentId} and contains no file name")
  void keyShape() {
    StorageKey key = StorageKeyFactory.create(new OwnerRef(OwnerType.JOB_SEEKER, OWNER), ID);

    assertThat(key.value()).isEqualTo("JOB_SEEKER/" + OWNER + "/" + ID.value());
    assertThat(key.value()).doesNotContain(".pdf");
  }

  @Test
  @DisplayName("StoredDocumentFactory stamps the clock time and keeps the detected type")
  void factory() {
    Instant now = Instant.parse("2026-12-03T10:00:00Z");
    OwnerRef owner = new OwnerRef(OwnerType.EMPLOYER, OWNER);
    StorageKey key = StorageKeyFactory.create(owner, ID);

    StoredDocument doc =
        StoredDocumentFactory.create(
            ID,
            owner,
            DocumentPurpose.COMPANY_LOGO,
            "logo.png",
            "image/png",
            10,
            "a".repeat(64),
            key,
            Clock.fixed(now, ZoneOffset.UTC));

    assertThat(doc.uploadedAt()).isEqualTo(now);
    assertThat(doc.contentType()).isEqualTo("image/png");
    assertThat(doc.storageKey()).isEqualTo(key);
    assertThat(doc.isPublic()).isTrue();
    assertThat(doc.deletedAt()).isNull();
  }
}
