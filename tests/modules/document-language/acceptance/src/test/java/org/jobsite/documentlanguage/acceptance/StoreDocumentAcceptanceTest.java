package org.jobsite.documentlanguage.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.documentlanguage.acceptance.support.Codes.DOCX;
import static org.jobsite.documentlanguage.acceptance.support.Codes.EMPTY_FILE;
import static org.jobsite.documentlanguage.acceptance.support.Codes.FILE_TOO_LARGE;
import static org.jobsite.documentlanguage.acceptance.support.Codes.MB;
import static org.jobsite.documentlanguage.acceptance.support.Codes.PDF;
import static org.jobsite.documentlanguage.acceptance.support.Codes.STORAGE_UNAVAILABLE;
import static org.jobsite.documentlanguage.acceptance.support.Codes.TXT;
import static org.jobsite.documentlanguage.acceptance.support.Codes.UNSUPPORTED_FORMAT;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.EMPLOYER;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.SEEKER;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.T0;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.request;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertSuccess;

import java.io.ByteArrayInputStream;
import java.util.stream.Stream;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.documentlanguage.acceptance.support.CountingInputStream;
import org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness;
import org.jobsite.documentlanguage.acceptance.support.Fixtures;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Slice S2 — StoreDocument and GetDocumentMetadata through {@code DocumentStore.store/find}
 * (INV-01, 02, 03; AC-01, 02, 03).
 */
@Tag("BC-03")
class StoreDocumentAcceptanceTest {

  /**
   * Streaming must stop at the limit. A bounded stream stops at max + 1 bytes; one read buffer of
   * slack (8 KiB) is allowed so that a buffered reader does not fail the test (plan S2 step 2).
   */
  private static final long READ_SLACK = 8 * 1024;

  private final DocumentLanguageHarness dls = new DocumentLanguageHarness();

  static Stream<Arguments> cvFormats() {
    return Stream.of(
        Arguments.of("cv.pdf", Fixtures.pdf("curriculum vitae"), PDF),
        Arguments.of("cv.docx", Fixtures.docx("curriculum vitae"), DOCX),
        Arguments.of("cv.txt", Fixtures.txt("curriculum vitae"), TXT));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("cvFormats")
  @DisplayName(
      "T-BC03-A01 AC-BC03-01 store a CV (PDF, DOCX, TXT) within the limit: blob put once, metadata row, returns DocumentId")
  void storeCv(String filename, byte[] bytes, String detectedType) {
    StoredDocumentView view =
        assertSuccess(dls.store(OwnerType.JOB_SEEKER, SEEKER, DocumentPurpose.CV, filename, bytes));

    assertThat(view.documentId()).isNotNull();
    assertThat(view.ownerType()).isEqualTo(OwnerType.JOB_SEEKER);
    assertThat(view.ownerId()).isEqualTo(SEEKER);
    assertThat(view.purpose()).isEqualTo(DocumentPurpose.CV);
    assertThat(view.originalFilename()).isEqualTo(filename);
    assertThat(view.contentType()).isEqualTo(detectedType);
    assertThat(view.sizeBytes()).isEqualTo(bytes.length);
    assertThat(view.uploadedAt()).isEqualTo(T0);

    assertThat(dls.blobs.putCount()).isOne();
    StoredDocument row = dls.row(view.documentId());
    assertThat(dls.blobs.bytes(row.storageKey())).isEqualTo(bytes);
    assertThat(row.storageKey().value())
        .contains(SEEKER.toString())
        .contains(view.documentId().value().toString())
        .doesNotContain(filename);
    assertThat(dls.store.find(view.documentId())).contains(view);
  }

  @Test
  @DisplayName("AC-BC03-01 find of an unknown DocumentId is empty")
  void findUnknown() {
    assertThat(
            dls.store.find(
                new org.jobsite.buildingblocks.sharedkernel.DocumentId(
                    java.util.UUID.fromString("00000000-0000-4000-8000-0000000fffff"))))
        .isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC03-A02 AC-BC03-02 a file named cv.pdf whose bytes are PNG is rejected with UNSUPPORTED_FORMAT (detected type wins); no blob, no row; detail lists the allowed types")
  void detectedTypeWins() {
    Error error =
        assertFailure(
            dls.store.store(
                new StoreDocumentRequest(
                    OwnerType.JOB_SEEKER,
                    SEEKER,
                    DocumentPurpose.CV,
                    "cv.pdf",
                    "application/pdf",
                    Fixtures.png("not a pdf").length,
                    new ByteArrayInputStream(Fixtures.png("not a pdf")))),
            UNSUPPORTED_FORMAT,
            ErrorKind.VALIDATION);

    assertThat(error.message()).contains(PDF, DOCX, TXT);
    assertThat(dls.blobs.size()).isZero();
    assertThat(dls.documents.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC03-A03 AC-BC03-02 a 6 MB CV whose declared size is honest is rejected with FILE_TOO_LARGE; detail has maxSizeBytes; no blob, no row")
  void declaredTooLarge() {
    CountingInputStream content = Fixtures.generatedPdf(6 * MB);

    Error error =
        assertFailure(
            dls.store.store(
                request(
                    OwnerType.JOB_SEEKER, SEEKER, DocumentPurpose.CV, "big.pdf", 6 * MB, content)),
            FILE_TOO_LARGE,
            ErrorKind.VALIDATION);

    assertThat(error.message()).contains(String.valueOf(5 * MB));
    assertThat(content.bytesRead()).isLessThanOrEqualTo(5 * MB + 1 + READ_SLACK);
    assertThat(dls.blobs.size()).isZero();
    assertThat(dls.blobs.putCount()).isZero();
    assertThat(dls.documents.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC03-A03 AC-BC03-02 INV-BC03-02 a 6 MB CV declared as 1 MB is rejected with FILE_TOO_LARGE while streaming; streaming stops at the limit; no blob, no row")
  void streamedTooLarge() {
    CountingInputStream content = Fixtures.generatedPdf(6 * MB);

    assertFailure(
        dls.store.store(
            request(OwnerType.JOB_SEEKER, SEEKER, DocumentPurpose.CV, "big.pdf", MB, content)),
        FILE_TOO_LARGE,
        ErrorKind.VALIDATION);

    assertThat(content.bytesRead()).isLessThanOrEqualTo(5 * MB + 1 + READ_SLACK);
    assertThat(dls.blobs.size()).isZero();
    assertThat(dls.documents.size()).isZero();
  }

  @Test
  @DisplayName("AC-BC03-02 a CV of exactly 5 MB is accepted (limit inclusive)")
  void exactlyAtLimit() {
    byte[] bytes = Fixtures.pdfOfSize(5 * MB);

    StoredDocumentView view =
        assertSuccess(
            dls.store(OwnerType.JOB_SEEKER, SEEKER, DocumentPurpose.CV, "max.pdf", bytes));

    assertThat(view.sizeBytes()).isEqualTo(5 * MB);
  }

  @Test
  @DisplayName(
      "AC-BC03-02 AC-BC03-12 a company image of 2 MB + 1 byte is rejected with FILE_TOO_LARGE (detail 2097152)")
  void companyImageTooLarge() {
    Error error =
        assertFailure(
            dls.store(
                OwnerType.EMPLOYER,
                EMPLOYER,
                DocumentPurpose.COMPANY_IMAGE,
                "office.png",
                Fixtures.pngOfSize(2 * MB + 1)),
            FILE_TOO_LARGE,
            ErrorKind.VALIDATION);

    assertThat(error.message()).contains(String.valueOf(2 * MB));
    assertThat(dls.blobs.size()).isZero();
  }

  @Test
  @DisplayName("BC-03 §10 an empty file is rejected with EMPTY_FILE; no blob, no row")
  void emptyFile() {
    assertFailure(
        dls.store(OwnerType.JOB_SEEKER, SEEKER, DocumentPurpose.CV, "empty.txt", new byte[0]),
        EMPTY_FILE,
        ErrorKind.VALIDATION);

    assertThat(dls.blobs.size()).isZero();
    assertThat(dls.documents.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC03-A04 AC-BC03-03 INV-BC03-03 when the blob put fails, store returns STORAGE_UNAVAILABLE (kind UNAVAILABLE) and no row is written")
  void putFails() {
    dls.blobs.failPuts(true);

    assertFailure(
        dls.store(OwnerType.JOB_SEEKER, SEEKER, DocumentPurpose.CV, "cv.pdf", Fixtures.pdf("cv")),
        STORAGE_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);

    assertThat(dls.documents.size()).isZero();
    assertThat(dls.blobs.size()).isZero();
  }

  @Test
  @DisplayName("BC-03 §8 storing a document publishes no integration event")
  void storePublishesNothing() {
    dls.givenSeekerCv("cv.pdf", Fixtures.pdf("cv"));

    assertThat(dls.events.events()).isEmpty();
  }
}
