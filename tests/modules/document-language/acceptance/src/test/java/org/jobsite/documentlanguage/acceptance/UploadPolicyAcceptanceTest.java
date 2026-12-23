package org.jobsite.documentlanguage.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.documentlanguage.acceptance.support.Codes.DOCX;
import static org.jobsite.documentlanguage.acceptance.support.Codes.JPEG;
import static org.jobsite.documentlanguage.acceptance.support.Codes.MB;
import static org.jobsite.documentlanguage.acceptance.support.Codes.PDF;
import static org.jobsite.documentlanguage.acceptance.support.Codes.PNG;
import static org.jobsite.documentlanguage.acceptance.support.Codes.TXT;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Slice S1 — GetUploadPolicy through {@code DocumentStore.uploadPolicy} (§5.3; AC-06, AC-12). */
@Tag("BC-03")
class UploadPolicyAcceptanceTest {

  private final DocumentLanguageHarness dls = new DocumentLanguageHarness();

  @Test
  @DisplayName(
      "T-BC03-A07 AC-BC03-06 uploadPolicy(SUPPLEMENTARY_DOCUMENT) returns PDF/JPEG/PNG, 5 MB, maxFilesPerOwner=null, not public")
  void supplementaryDocumentPolicy() {
    UploadPolicyView policy = dls.store.uploadPolicy(DocumentPurpose.SUPPLEMENTARY_DOCUMENT);

    assertThat(policy.purpose()).isEqualTo(DocumentPurpose.SUPPLEMENTARY_DOCUMENT);
    assertThat(policy.allowedContentTypes()).containsExactlyInAnyOrder(PDF, JPEG, PNG);
    assertThat(policy.maxSizeBytes()).isEqualTo(5 * MB);
    assertThat(policy.maxFilesPerOwner()).isNull();
    assertThat(policy.publicReadable()).isFalse();
    assertThat(policy.allowedExtensions()).isNotEmpty();
  }

  static Stream<Arguments> section53() {
    return Stream.of(
        Arguments.of(DocumentPurpose.CV, List.of(PDF, DOCX, TXT), 5 * MB, null, false),
        Arguments.of(
            DocumentPurpose.SUPPLEMENTARY_DOCUMENT, List.of(PDF, JPEG, PNG), 5 * MB, null, false),
        Arguments.of(
            DocumentPurpose.COMPANY_DOCUMENT, List.of(PDF, JPEG, PNG), 5 * MB, null, false),
        Arguments.of(DocumentPurpose.COMPANY_LOGO, List.of(PNG, JPEG), 2 * MB, null, true),
        Arguments.of(DocumentPurpose.COMPANY_IMAGE, List.of(PNG, JPEG), 2 * MB, 10, true));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("section53")
  @DisplayName(
      "AC-BC03-12 AC-BC03-06 uploadPolicy returns exactly the §5.3 values for every purpose (G-XQ-21)")
  void everyPurposeExactly(
      DocumentPurpose purpose,
      List<String> types,
      long maxSize,
      Integer maxFiles,
      boolean publicReadable) {
    UploadPolicyView policy = dls.store.uploadPolicy(purpose);

    assertThat(policy.purpose()).isEqualTo(purpose);
    assertThat(policy.allowedContentTypes()).containsExactlyInAnyOrderElementsOf(types);
    assertThat(policy.maxSizeBytes()).isEqualTo(maxSize);
    assertThat(policy.maxFilesPerOwner()).isEqualTo(maxFiles);
    assertThat(policy.publicReadable()).isEqualTo(publicReadable);
    String extensions = String.join(",", policy.allowedExtensions()).toLowerCase(Locale.ROOT);
    for (String type : types) {
      String ext =
          switch (type) {
            case PDF -> "pdf";
            case DOCX -> "docx";
            case TXT -> "txt";
            case PNG -> "png";
            default -> "jp";
          };
      assertThat(extensions).as("display extensions of %s", purpose).contains(ext);
    }
  }
}
