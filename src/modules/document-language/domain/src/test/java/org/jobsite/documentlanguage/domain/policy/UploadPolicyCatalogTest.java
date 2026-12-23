package org.jobsite.documentlanguage.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.documentlanguage.domain.policy.UploadPolicyCatalog.MB;

import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.DocumentPurpose;
import org.jobsite.documentlanguage.domain.model.UploadPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("BC-03")
class UploadPolicyCatalogTest {

  private static final String PDF = "application/pdf";
  private static final String DOCX =
      "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
  private static final String TXT = "text/plain";
  private static final String PNG = "image/png";
  private static final String JPEG = "image/jpeg";

  private final UploadPolicyCatalog catalog = UploadPolicyCatalog.defaults();
  private final UploadPolicy cv = catalog.forPurpose(DocumentPurpose.CV);

  @Test
  @DisplayName("T-BC03-U01 CV policy accepts application/pdf of 1 MB")
  void cvAcceptsPdf() {
    assertThat(cv.check(PDF, MB).isSuccess()).isTrue();
  }

  @Test
  @DisplayName("T-BC03-U02 CV policy accepts DOCX and text/plain (parameters ignored)")
  void cvAcceptsDocxAndTxt() {
    assertThat(cv.check(DOCX, MB).isSuccess()).isTrue();
    assertThat(cv.check(TXT, MB).isSuccess()).isTrue();
    assertThat(cv.check("Text/Plain; charset=UTF-8", MB).isSuccess()).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC03-U03 CV policy rejects image/png with UNSUPPORTED_FORMAT listing PDF, DOCX, TXT")
  void cvRejectsPng() {
    Result<Void> r = cv.check(PNG, MB);

    assertThat(r.error().code()).isEqualTo(DocumentLanguageErrors.UNSUPPORTED_FORMAT);
    assertThat(r.error().kind()).isEqualTo(ErrorKind.VALIDATION);
    assertThat(r.error().message()).contains(PDF, DOCX, TXT);
    assertThat(cv.check(null, MB).isFailure()).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC03-U04 CV policy: 5 MB passes, 5 MB + 1 byte is FILE_TOO_LARGE with maxSizeBytes")
  void cvTooLarge() {
    assertThat(cv.check(PDF, 5 * MB).isSuccess()).isTrue();
    Result<Void> r = cv.check(PDF, 5 * MB + 1);

    assertThat(r.error().code()).isEqualTo(DocumentLanguageErrors.FILE_TOO_LARGE);
    assertThat(r.error().kind()).isEqualTo(ErrorKind.VALIDATION);
    assertThat(r.error().message()).contains(String.valueOf(5 * MB));
    assertThat(cv.check(PNG, 5 * MB + 1).error().code())
        .as("size is checked first")
        .isEqualTo(DocumentLanguageErrors.FILE_TOO_LARGE);
  }

  @Test
  @DisplayName("T-BC03-U09 UploadPolicyCatalog values exactly as §5.3")
  void catalogValues() {
    assertPolicy(DocumentPurpose.CV, List.of(PDF, DOCX, TXT), 5 * MB, null);
    assertPolicy(DocumentPurpose.SUPPLEMENTARY_DOCUMENT, List.of(PDF, JPEG, PNG), 5 * MB, null);
    assertPolicy(DocumentPurpose.COMPANY_DOCUMENT, List.of(PDF, JPEG, PNG), 5 * MB, null);
    assertPolicy(DocumentPurpose.COMPANY_LOGO, List.of(PNG, JPEG), 2 * MB, null);
    assertPolicy(DocumentPurpose.COMPANY_IMAGE, List.of(PNG, JPEG), 2 * MB, 10);
    assertThat(catalog.all()).hasSize(5);
    assertThat(catalog.all().get(0).purpose()).isEqualTo(DocumentPurpose.CV);
  }

  private void assertPolicy(DocumentPurpose p, List<String> types, long max, Integer files) {
    UploadPolicy policy = catalog.forPurpose(p);
    assertThat(policy.purpose()).isEqualTo(p);
    assertThat(policy.allowedContentTypes()).containsExactlyInAnyOrderElementsOf(types);
    assertThat(policy.maxSizeBytes()).isEqualTo(max);
    assertThat(policy.maxFilesPerOwner()).isEqualTo(files);
    assertThat(policy.allowedExtensions()).isNotEmpty();
  }

  @Test
  @DisplayName("T-BC03-U11 company image policy rejects a PNG of 2 MB + 1 byte with FILE_TOO_LARGE")
  void companyImageTooLarge() {
    UploadPolicy image = catalog.forPurpose(DocumentPurpose.COMPANY_IMAGE);

    assertThat(image.check(PNG, 2 * MB).isSuccess()).isTrue();
    assertThat(image.check(PNG, 2 * MB + 1).error().code())
        .isEqualTo(DocumentLanguageErrors.FILE_TOO_LARGE);
    assertThat(image.check(PDF, MB).error().code())
        .isEqualTo(DocumentLanguageErrors.UNSUPPORTED_FORMAT);
  }

  @Test
  @DisplayName("overrides replace only the given fields of one purpose")
  void overrides() {
    UploadPolicyCatalog changed =
        catalog.withOverrides(
            Map.of(
                DocumentPurpose.CV, new UploadPolicyOverride(null, null, 7 * MB, null),
                DocumentPurpose.COMPANY_IMAGE,
                    new UploadPolicyOverride(List.of(PNG), List.of("png"), null, 3)));

    UploadPolicy cvChanged = changed.forPurpose(DocumentPurpose.CV);
    assertThat(cvChanged.maxSizeBytes()).isEqualTo(7 * MB);
    assertThat(cvChanged.allowedContentTypes()).isEqualTo(cv.allowedContentTypes());
    assertThat(cvChanged.allowedExtensions()).isEqualTo(cv.allowedExtensions());
    assertThat(cvChanged.maxFilesPerOwner()).isNull();
    UploadPolicy image = changed.forPurpose(DocumentPurpose.COMPANY_IMAGE);
    assertThat(image.allowedContentTypes()).containsExactly(PNG);
    assertThat(image.allowedExtensions()).containsExactly("png");
    assertThat(image.maxSizeBytes()).isEqualTo(2 * MB);
    assertThat(image.maxFilesPerOwner()).isEqualTo(3);
    assertThat(catalog.forPurpose(DocumentPurpose.CV).maxSizeBytes()).isEqualTo(5 * MB);
  }

  @ParameterizedTest
  @EnumSource(DocumentPurpose.class)
  @DisplayName("T-BC03-U10 PublicAccessPolicy is true only for COMPANY_LOGO and COMPANY_IMAGE")
  void publicAccess(DocumentPurpose p) {
    boolean expected = p == DocumentPurpose.COMPANY_LOGO || p == DocumentPurpose.COMPANY_IMAGE;
    assertThat(PublicAccessPolicy.mayBePublic(p)).isEqualTo(expected);
  }
}
