package org.jobsite.documentlanguage.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.documentlanguage.acceptance.support.Codes.EXTRACTION_FAILED;
import static org.jobsite.documentlanguage.acceptance.support.Codes.NOT_FOUND;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.SEEKER;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertSuccess;

import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness;
import org.jobsite.documentlanguage.acceptance.support.Fixtures;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.ExtractedTextView;
import org.jobsite.documentlanguage.contracts.api.ExtractionMethod;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S3 — ExtractText through {@code TextExtractor.extract} (AC-08). */
@Tag("BC-03")
class ExtractTextAcceptanceTest {

  private final DocumentLanguageHarness dls = new DocumentLanguageHarness();

  @Test
  @DisplayName(
      "T-BC03-A08 AC-BC03-08 extract of a text PDF returns its raw text with method NATIVE")
  void textPdfNative() {
    byte[] pdf = Fixtures.pdf("text pdf");
    dls.extraction.nativeText(pdf, "Software developer, 5 years Java");
    DocumentId id = dls.givenSeekerCv("cv.pdf", pdf);

    ExtractedTextView view = assertSuccess(dls.extractor.extract(id));

    assertThat(view.documentId()).isEqualTo(id);
    assertThat(view.text()).isEqualTo("Software developer, 5 years Java");
    assertThat(view.method()).isEqualTo(ExtractionMethod.NATIVE);
  }

  @Test
  @DisplayName(
      "T-BC03-A08 AC-BC03-08 extract of DOCX and TXT CVs returns raw text with method NATIVE")
  void docxAndTxtNative() {
    byte[] docx = Fixtures.docx("docx cv");
    dls.extraction.nativeText(docx, "مطور برمجيات");
    DocumentId docxId = dls.givenSeekerCv("cv.docx", docx);
    DocumentId txtId = dls.givenSeekerCv("cv.txt", Fixtures.txt("Plain text CV"));

    ExtractedTextView fromDocx = assertSuccess(dls.extractor.extract(docxId));
    ExtractedTextView fromTxt = assertSuccess(dls.extractor.extract(txtId));

    assertThat(fromDocx.text()).isEqualTo("مطور برمجيات");
    assertThat(fromDocx.method()).isEqualTo(ExtractionMethod.NATIVE);
    assertThat(fromTxt.text()).isEqualTo("Plain text CV");
    assertThat(fromTxt.method()).isEqualTo(ExtractionMethod.NATIVE);
  }

  @Test
  @DisplayName(
      "T-BC03-A08 AC-BC03-08 extract of a scanned (image-only) PDF and a scanned image returns OCR text with method OCR")
  void scannedOcr() {
    byte[] scannedPdf = Fixtures.pdf("scanned pages");
    byte[] scannedPng = Fixtures.png("scanned page");
    dls.extraction.ocrText(scannedPdf, "مهندس شبكات");
    dls.extraction.ocrText(scannedPng, "Network engineer");
    DocumentId pdfId = dls.givenSeekerCv("scan.pdf", scannedPdf);
    DocumentId pngId =
        dls.givenStored(
            OwnerType.JOB_SEEKER,
            SEEKER,
            DocumentPurpose.SUPPLEMENTARY_DOCUMENT,
            "scan.png",
            scannedPng);

    ExtractedTextView fromPdf = assertSuccess(dls.extractor.extract(pdfId));
    ExtractedTextView fromPng = assertSuccess(dls.extractor.extract(pngId));

    assertThat(fromPdf.method()).isEqualTo(ExtractionMethod.OCR);
    assertThat(fromPdf.text()).isEqualTo("مهندس شبكات");
    assertThat(fromPng.method()).isEqualTo(ExtractionMethod.OCR);
    assertThat(fromPng.text()).isEqualTo("Network engineer");
  }

  @Test
  @DisplayName("T-BC03-A09 AC-BC03-08 an engine failure yields EXTRACTION_FAILED")
  void engineFailure() {
    byte[] pdf = Fixtures.pdf("broken");
    dls.extraction.fails(pdf);
    DocumentId id = dls.givenSeekerCv("cv.pdf", pdf);

    assertFailure(dls.extractor.extract(id), EXTRACTION_FAILED);
  }

  @Test
  @DisplayName(
      "T-BC03-A09 AC-BC03-08 an engine exception yields EXTRACTION_FAILED (kind VALIDATION)")
  void engineThrows() {
    byte[] pdf = Fixtures.pdf("crashing");
    dls.extraction.throwsOn(pdf);
    DocumentId id = dls.givenSeekerCv("cv.pdf", pdf);

    assertFailure(dls.extractor.extract(id), EXTRACTION_FAILED, ErrorKind.VALIDATION);
  }

  @Test
  @DisplayName("T-BC03-A09 AC-BC03-08 empty OCR text yields EXTRACTION_FAILED (kind VALIDATION)")
  void emptyOcr() {
    byte[] png = Fixtures.png("blank scan");
    dls.extraction.emptyOcr(png);
    DocumentId id =
        dls.givenStored(
            OwnerType.JOB_SEEKER, SEEKER, DocumentPurpose.SUPPLEMENTARY_DOCUMENT, "blank.png", png);

    assertFailure(dls.extractor.extract(id), EXTRACTION_FAILED, ErrorKind.VALIDATION);
  }

  @Test
  @DisplayName("AC-BC03-08 extract of an unknown document fails with NOT_FOUND")
  void unknown() {
    assertFailure(
        dls.extractor.extract(
            new DocumentId(UUID.fromString("00000000-0000-4000-8000-0000000fffff"))),
        NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }
}
