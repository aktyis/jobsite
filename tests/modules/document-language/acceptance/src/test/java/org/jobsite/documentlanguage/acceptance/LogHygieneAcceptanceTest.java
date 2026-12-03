package org.jobsite.documentlanguage.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.EMPLOYER;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.SEEKER;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.documentlanguage.acceptance.support.CountingInputStream;
import org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness;
import org.jobsite.documentlanguage.acceptance.support.Fixtures;
import org.jobsite.documentlanguage.acceptance.support.ResultAssertions;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 — log and message hygiene (INV-08, NFR-39; AC-10): replays the A01–A13 and A15
 * scenarios, success and failure paths, with distinctive file names, contents and texts, and checks
 * that none of them reaches a log line, an error message or an event.
 */
@Tag("BC-03")
class LogHygieneAcceptanceTest {

  private static final String CV_NAME = "cv-ahmad-khalil-secret.pdf";
  private static final String PNG_AS_PDF = "cv-masquerade-secret.pdf";
  private static final String BIG_NAME = "cv-huge-secret.pdf";
  private static final String LOGO_NAME = "acme-logo-secret.png";
  private static final String SUPP_NAME = "medical-report-secret.pdf";
  private static final String CONTENT = "CONTENT-MARKER-7f3a national id 4023-1187";
  private static final String EXTRACTED = "EXTRACTED-MARKER Ahmad Khalil born 1990 Nablus";
  private static final String OCR_TEXT = "OCR-MARKER مهندس شبكات خليل";
  private static final String TRANSLATE_SOURCE = "TRANSLATE-MARKER مطور برمجيات سري";

  private static final List<String> SECRETS =
      List.of(
          CV_NAME,
          "cv-ahmad-khalil-secret",
          PNG_AS_PDF,
          BIG_NAME,
          LOGO_NAME,
          SUPP_NAME,
          "CONTENT-MARKER",
          "EXTRACTED-MARKER",
          "OCR-MARKER",
          "TRANSLATE-MARKER",
          "Ahmad Khalil");

  private final DocumentLanguageHarness dls = new DocumentLanguageHarness();
  private final List<Result<?>> results = new ArrayList<>();

  private <T> T record(Result<T> result) {
    results.add(result);
    return result.isSuccess() ? result.value() : null;
  }

  /** A seed store: must succeed (a failure here would hide the scenario under test). */
  private DocumentId seed(Result<StoredDocumentView> result) {
    results.add(result);
    return ResultAssertions.assertSuccess(result).documentId();
  }

  private void runScenarios() {
    byte[] cv = Fixtures.pdf(CONTENT);
    dls.extraction.nativeText(cv, EXTRACTED);
    DocumentId cvId =
        seed(dls.store(OwnerType.JOB_SEEKER, SEEKER, DocumentPurpose.CV, CV_NAME, cv));
    record(
        dls.store(
            OwnerType.JOB_SEEKER, SEEKER, DocumentPurpose.CV, PNG_AS_PDF, Fixtures.png(CONTENT)));
    CountingInputStream big = Fixtures.generatedPdf(6 * 1024 * 1024);
    record(
        dls.store.store(
            new StoreDocumentRequest(
                OwnerType.JOB_SEEKER,
                SEEKER,
                DocumentPurpose.CV,
                BIG_NAME,
                "application/pdf",
                1024,
                big)));
    dls.blobs.failPuts(true);
    record(dls.store(OwnerType.JOB_SEEKER, SEEKER, DocumentPurpose.CV, CV_NAME, cv));
    dls.blobs.failPuts(false);

    record(dls.extractor.extract(cvId));
    byte[] scanned = Fixtures.png(CONTENT + " scan");
    dls.extraction.ocrText(scanned, OCR_TEXT);
    DocumentId scanId =
        seed(
            dls.store(
                OwnerType.JOB_SEEKER,
                SEEKER,
                DocumentPurpose.SUPPLEMENTARY_DOCUMENT,
                SUPP_NAME,
                scanned));
    record(dls.extractor.extract(scanId));
    byte[] broken = Fixtures.pdf(CONTENT + " broken");
    dls.extraction.throwsOn(broken);
    DocumentId brokenId =
        seed(dls.store(OwnerType.JOB_SEEKER, SEEKER, DocumentPurpose.CV, CV_NAME, broken));
    record(dls.extractor.extract(brokenId));

    record(dls.translator.translate(TRANSLATE_SOURCE, Language.AR, Language.EN));
    record(dls.translator.translate(TRANSLATE_SOURCE, Language.AR, Language.AR));
    record(dls.translator.translate(TRANSLATE_SOURCE.repeat(1000), Language.AR, Language.EN));
    dls.translation.throwsException();
    record(dls.translator.translate(TRANSLATE_SOURCE, Language.AR, Language.EN));

    DocumentId logoId =
        seed(
            dls.store(
                OwnerType.EMPLOYER,
                EMPLOYER,
                DocumentPurpose.COMPANY_LOGO,
                LOGO_NAME,
                Fixtures.png(CONTENT)));
    record(dls.store.publicUrl(logoId));
    record(dls.store.publicUrl(cvId));
    record(dls.store.signedUrl(cvId, Duration.ofMinutes(5)));

    dls.blobs.failDeletesAfter(0);
    record(dls.store.delete(cvId));
    record(dls.deliver(dls.accountDeletionRequested(SEEKER)));
    dls.blobs.failDeletesAfter(-1);
    record(dls.store.delete(logoId));
    record(dls.store.signedUrl(logoId, Duration.ofMinutes(5)));
    record(dls.deliver(dls.accountDeletionRequested(SEEKER)));
  }

  @Test
  @DisplayName(
      "T-BC03-A14 AC-BC03-10 INV-BC03-08 no log line, error message or event carries file names, file content or extracted text (A01–A13, A15 replayed)")
  void noSensitiveDataInLogsMessagesOrEvents() {
    List<String> lines;
    try (var capture = new org.jobsite.documentlanguage.acceptance.support.LogCapture()) {
      runScenarios();
      lines = capture.lines();
    }

    assertThat(results).anyMatch(Result::isFailure).anyMatch(Result::isSuccess);
    for (String secret : SECRETS) {
      assertThat(lines)
          .as("log lines must not contain %s", secret)
          .noneMatch(l -> l.contains(secret));
      assertThat(results)
          .as("error messages must not contain %s", secret)
          .filteredOn(Result::isFailure)
          .noneMatch(r -> r.error().message().contains(secret));
      assertThat(dls.events.events())
          .as("events must not contain %s", secret)
          .noneMatch(e -> e.toString().contains(secret));
    }
  }
}
