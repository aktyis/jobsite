package org.jobsite.documentlanguage.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.policy.UploadPolicyCatalog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-03")
class PurgeSeekerDocumentsHandlerTest {

  private static final Instant T0 = Instant.parse("2026-12-07T10:00:00Z");
  private static final UUID SEEKER = UUID.fromString("00000000-0000-4000-a000-000000005e01");
  private static final UUID OTHER = UUID.fromString("00000000-0000-4000-a000-000000005e02");

  private final Clock clock = Clock.fixed(T0, ZoneOffset.UTC);
  private final Fakes.Repo repo = new Fakes.Repo();
  private final Fakes.Blobs blobs = new Fakes.Blobs();
  private final StoreDocumentHandler store =
      new StoreDocumentHandler(
          repo, blobs, new Fakes.Detector(), UploadPolicyCatalog.defaults(), clock, Fakes.ids());
  private final DeleteDocumentHandler delete = new DeleteDocumentHandler(repo, blobs, clock);
  private final PurgeSeekerDocumentsHandler purge =
      new PurgeSeekerDocumentsHandler(repo, blobs, clock);

  private DocumentId storeCv(UUID owner, String filename) {
    byte[] bytes = "%PDF-1.4 cv".getBytes(StandardCharsets.US_ASCII);
    Result<?> r =
        store.handle(
            new StoreDocument(
                new StoreDocumentRequest(
                    OwnerType.JOB_SEEKER,
                    owner,
                    DocumentPurpose.CV,
                    filename,
                    "application/pdf",
                    bytes.length,
                    new ByteArrayInputStream(bytes))));
    assertThat(r.isSuccess()).isTrue();
    return ((org.jobsite.documentlanguage.contracts.api.StoredDocumentView) r.value()).documentId();
  }

  private Result<Integer> purge(UUID seeker) {
    return purge.handle(
        new PurgeSeekerDocumentsCommand(
            new JobSeekerId(seeker), UUID.fromString("00000000-0000-4000-a000-0000000e0001")));
  }

  private StoredDocument row(DocumentId id) {
    return repo.findById(id).orElseThrow();
  }

  @Test
  @DisplayName(
      "B2 INV-BC03-07: store → delete (CV replace) → purge erases the file name of the deleted row")
  void erasesFilenameOfAlreadyDeletedRow() {
    DocumentId old = storeCv(SEEKER, "cv-old.pdf");
    assertThat(delete.handle(new DeleteDocument(old)).isSuccess()).isTrue();
    Instant deletedAt = row(old).deletedAt();
    DocumentId current = storeCv(SEEKER, "cv-new.pdf");
    blobs.deletes.clear();

    Result<Integer> r = purge(SEEKER);

    assertThat(r.value()).isEqualTo(2);
    assertThat(row(old).originalFilename()).isNull();
    assertThat(row(old).deletedAt()).as("first deletedAt kept").isEqualTo(deletedAt);
    assertThat(row(current).originalFilename()).isNull();
    assertThat(row(current).isDeleted()).isTrue();
    assertThat(blobs.deletes)
        .as("only the undeleted row's blob is deleted")
        .containsExactly(row(current).storageKey().value());
  }

  @Test
  @DisplayName("a second purge changes nothing and deletes no blob (idempotent)")
  void idempotent() {
    storeCv(SEEKER, "cv.pdf");
    assertThat(purge(SEEKER).value()).isEqualTo(1);
    blobs.deletes.clear();

    Result<Integer> again = purge(SEEKER);

    assertThat(again.value()).isZero();
    assertThat(blobs.deletes).isEmpty();
    assertThat(repo.saveAllCalls.get(repo.saveAllCalls.size() - 1)).isEmpty();
  }

  @Test
  @DisplayName("other seekers' documents are untouched")
  void otherSeekerUntouched() {
    DocumentId mine = storeCv(SEEKER, "cv.pdf");
    DocumentId theirs = storeCv(OTHER, "their-cv.pdf");

    purge(SEEKER);

    assertThat(row(mine).originalFilename()).isNull();
    assertThat(row(theirs).originalFilename()).isEqualTo("their-cv.pdf");
    assertThat(row(theirs).isDeleted()).isFalse();
  }

  @Test
  @DisplayName("a blob delete failure is STORAGE_UNAVAILABLE (UNAVAILABLE) and saves nothing")
  void blobFailure() {
    DocumentId id = storeCv(SEEKER, "cv.pdf");
    blobs.failDeletes = true;

    Result<Integer> r = purge(SEEKER);

    assertThat(r.error().code()).isEqualTo(DocumentLanguageErrors.STORAGE_UNAVAILABLE);
    assertThat(r.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(repo.saveAllCalls).isEmpty();
    assertThat(row(id).originalFilename()).isEqualTo("cv.pdf");
  }

  @Test
  @DisplayName("an unknown seeker purges zero documents successfully")
  void noDocuments() {
    assertThat(purge(OTHER).value()).isZero();
  }
}
