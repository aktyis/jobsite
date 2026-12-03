package org.jobsite.documentlanguage.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.documentlanguage.acceptance.support.Codes.NOT_FOUND;
import static org.jobsite.documentlanguage.acceptance.support.Codes.STORAGE_UNAVAILABLE;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.T0;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness;
import org.jobsite.documentlanguage.acceptance.support.Fixtures;
import org.jobsite.documentlanguage.contracts.api.SignedUrlView;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slices S4/S5 — DeleteDocument, replace, IssueSignedUrl and the deleted-document rule (INV-03, 04,
 * 05; AC-04, AC-05, AC-11).
 */
@Tag("BC-03")
class DeleteReplaceAndSignedUrlAcceptanceTest {

  private static final DocumentId UNKNOWN =
      new DocumentId(UUID.fromString("00000000-0000-4000-8000-0000000fffff"));

  private final DocumentLanguageHarness dls = new DocumentLanguageHarness();

  @Test
  @DisplayName(
      "T-BC03-A05 AC-BC03-05 AC-BC03-11 INV-BC03-04 after delete, signedUrl / publicUrl / extract all fail with NOT_FOUND, find is empty and the blobs are removed")
  void deletedDocumentIsUnreadable() {
    DocumentId cv = dls.givenSeekerCv("cv.pdf", Fixtures.pdf("cv"));
    DocumentId logo = dls.givenLogo("logo.png", Fixtures.png("logo"));
    StorageKey cvKey = dls.row(cv).storageKey();
    StorageKey logoKey = dls.row(logo).storageKey();

    assertSuccess(dls.store.delete(cv));
    assertSuccess(dls.store.delete(logo));

    assertFailure(dls.store.signedUrl(cv, Duration.ofMinutes(5)), NOT_FOUND, ErrorKind.NOT_FOUND);
    assertFailure(dls.extractor.extract(cv), NOT_FOUND, ErrorKind.NOT_FOUND);
    assertFailure(dls.store.publicUrl(logo), NOT_FOUND, ErrorKind.NOT_FOUND);
    assertThat(dls.store.find(cv)).isEmpty();
    assertThat(dls.store.find(logo)).isEmpty();
    assertThat(dls.blobs.contains(cvKey)).isFalse();
    assertThat(dls.blobs.contains(logoKey)).isFalse();
    assertThat(dls.row(cv).deletedAt()).isEqualTo(T0);
  }

  @Test
  @DisplayName(
      "T-BC03-A06 AC-BC03-04 replace = store new, then delete old: the new document is readable, the old one is not")
  void replace() {
    DocumentId old = dls.givenSeekerCv("cv-2025.pdf", Fixtures.pdf("old cv"));

    DocumentId fresh = dls.givenSeekerCv("cv-2026.pdf", Fixtures.pdf("new cv"));
    assertSuccess(dls.store.delete(old));

    assertThat(dls.store.find(fresh)).isPresent();
    assertSuccess(dls.store.signedUrl(fresh, Duration.ofMinutes(5)));
    assertThat(dls.blobs.contains(dls.row(fresh).storageKey())).isTrue();
    assertThat(dls.store.find(old)).isEmpty();
    assertFailure(dls.store.signedUrl(old, Duration.ofMinutes(5)), NOT_FOUND);
    assertThat(dls.blobs.contains(dls.row(old).storageKey())).isFalse();
  }

  @Test
  @DisplayName(
      "BC-03 §9.3 delete is idempotent: a second delete and a delete of an unknown id succeed")
  void deleteIdempotent() {
    DocumentId cv = dls.givenSeekerCv("cv.pdf", Fixtures.pdf("cv"));
    assertSuccess(dls.store.delete(cv));

    assertSuccess(dls.store.delete(cv));
    assertSuccess(dls.store.delete(UNKNOWN));
  }

  @Test
  @DisplayName(
      "INV-BC03-03 when the blob delete fails, delete returns STORAGE_UNAVAILABLE and the document stays readable")
  void deleteBlobFails() {
    DocumentId cv = dls.givenSeekerCv("cv.pdf", Fixtures.pdf("cv"));
    dls.blobs.failDeletesAfter(0);

    assertFailure(dls.store.delete(cv), STORAGE_UNAVAILABLE, ErrorKind.UNAVAILABLE);

    assertThat(dls.store.find(cv)).isPresent();
    assertSuccess(dls.store.signedUrl(cv, Duration.ofMinutes(5)));
  }

  @Test
  @DisplayName(
      "AC-BC03-05 a signed URL expires within 15 minutes: 1 h is capped to 15 min, null defaults to 5 min, 2 min stays 2 min")
  void signedUrlTtl() {
    DocumentId cv = dls.givenSeekerCv("cv-ahmad.pdf", Fixtures.pdf("cv"));

    SignedUrlView capped = assertSuccess(dls.store.signedUrl(cv, Duration.ofHours(1)));
    SignedUrlView byDefault = assertSuccess(dls.store.signedUrl(cv, null));
    SignedUrlView shortTtl = assertSuccess(dls.store.signedUrl(cv, Duration.ofMinutes(2)));

    assertThat(capped.expiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(15)));
    assertThat(byDefault.expiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(5)));
    assertThat(shortTtl.expiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(2)));
    assertThat(capped.url().toString()).doesNotContain("cv-ahmad");
  }

  @Test
  @DisplayName("AC-BC03-05 signedUrl of an unknown document fails with NOT_FOUND")
  void signedUrlUnknown() {
    assertFailure(dls.store.signedUrl(UNKNOWN, Duration.ofMinutes(5)), NOT_FOUND);
  }
}
