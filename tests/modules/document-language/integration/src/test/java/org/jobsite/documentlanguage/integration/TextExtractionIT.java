package org.jobsite.documentlanguage.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.ExtractedTextView;
import org.jobsite.documentlanguage.contracts.api.ExtractionMethod;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.integration.support.DocumentLanguageIntegrationTest;
import org.jobsite.documentlanguage.integration.support.RealFiles;
import org.jobsite.documentlanguage.integration.support.TesseractProbe;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S3 — {@code TikaTesseractExtractionEngine} on generated fixture CVs (AC-08). Native cases
 * always run; the OCR case needs the {@code tesseract} binary with {@code ara+eng} (host
 * Dockerfile, Q-BC03-PL-04) and is skipped by an assumption only when it is missing outside CI;
 * with {@code CI=true} (or {@code jobsite.requireOcr=true}) it must run.
 */
class TextExtractionIT extends DocumentLanguageIntegrationTest {

  private static final String ARABIC = "مطور برمجيات خبرة خمس سنوات";

  @Test
  @DisplayName("T-BC03-I06 AC-BC03-08 Tika on an English text PDF CV: non-empty NATIVE text")
  void englishPdf() {
    DocumentId id =
        givenStored(
            OwnerType.JOB_SEEKER,
            newOwner(),
            DocumentPurpose.CV,
            "cv-en.pdf",
            RealFiles.textPdf("Senior Java Developer Ramallah"));

    ExtractedTextView view = assertSuccess(textExtractor.extract(id));

    assertThat(view.method()).isEqualTo(ExtractionMethod.NATIVE);
    assertThat(view.text()).contains("Senior Java Developer Ramallah");
  }

  @Test
  @DisplayName("T-BC03-I06 AC-BC03-08 Tika on an Arabic DOCX CV: NATIVE text, Arabic preserved")
  void arabicDocx() {
    DocumentId id =
        givenStored(
            OwnerType.JOB_SEEKER,
            newOwner(),
            DocumentPurpose.CV,
            "cv-ar.docx",
            RealFiles.docx(ARABIC));

    ExtractedTextView view = assertSuccess(textExtractor.extract(id));

    assertThat(view.method()).isEqualTo(ExtractionMethod.NATIVE);
    assertThat(view.text()).contains(ARABIC);
  }

  @Test
  @DisplayName("AC-BC03-08 Tika on a TXT CV: NATIVE text")
  void plainText() {
    DocumentId id =
        givenStored(
            OwnerType.JOB_SEEKER,
            newOwner(),
            DocumentPurpose.CV,
            "cv.txt",
            "Network engineer, Gaza".getBytes(java.nio.charset.StandardCharsets.UTF_8));

    ExtractedTextView view = assertSuccess(textExtractor.extract(id));

    assertThat(view.method()).isEqualTo(ExtractionMethod.NATIVE);
    assertThat(view.text()).contains("Network engineer, Gaza");
  }

  @Test
  @DisplayName(
      "T-BC03-I06 AC-BC03-08 Tesseract ara+eng on a scanned Arabic image: OCR, non-empty, Arabic characters preserved")
  void scannedArabicImage() {
    assumeTrue(
        TesseractProbe.required() || TesseractProbe.available("ara", "eng"),
        "SKIPPED: tesseract with ara+eng not on PATH (Q-BC03-PL-04); required in CI");
    DocumentId id =
        givenStored(
            OwnerType.JOB_SEEKER,
            newOwner(),
            DocumentPurpose.SUPPLEMENTARY_DOCUMENT,
            "scan-ar.png",
            RealFiles.scannedArabicPng());

    ExtractedTextView view = assertSuccess(textExtractor.extract(id));

    assertThat(view.method()).isEqualTo(ExtractionMethod.OCR);
    assertThat(view.text()).isNotBlank();
    assertThat(view.text().codePoints().filter(c -> c >= 0x0600 && c <= 0x06FF).count())
        .as("Arabic letters in OCR text '%s'", view.text())
        .isGreaterThanOrEqualTo(4);
  }
}
