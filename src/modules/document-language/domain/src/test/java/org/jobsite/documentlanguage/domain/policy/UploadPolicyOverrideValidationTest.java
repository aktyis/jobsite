package org.jobsite.documentlanguage.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.jobsite.documentlanguage.domain.model.DocumentPurpose;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Code review S3: overrides can never enable active types or unreachable sizes. */
@Tag("BC-03")
class UploadPolicyOverrideValidationTest {

  private static UploadPolicyCatalog override(DocumentPurpose purpose, UploadPolicyOverride o) {
    return UploadPolicyCatalog.defaults().withOverrides(Map.of(purpose, o));
  }

  private static UploadPolicyOverride types(String... types) {
    return new UploadPolicyOverride(List.of(types), null, null, null);
  }

  @Test
  @DisplayName("public purposes accept only PNG and JPEG (served inline)")
  void publicPurposesOnlyRasterImages() {
    for (DocumentPurpose p : List.of(DocumentPurpose.COMPANY_LOGO, DocumentPurpose.COMPANY_IMAGE)) {
      for (String unsafe :
          List.of(
              "image/svg+xml",
              "text/html",
              "application/xml",
              "text/javascript",
              UploadPolicyCatalog.PDF,
              UploadPolicyCatalog.TXT)) {
        assertThatThrownBy(() -> override(p, types(unsafe)))
            .as("%s %s", p, unsafe)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(p.name());
      }
      assertThat(
              override(p, types("IMAGE/PNG; q=1", UploadPolicyCatalog.JPEG))
                  .forPurpose(p)
                  .allowedContentTypes())
          .hasSize(2);
    }
  }

  @Test
  @DisplayName("private purposes accept only the fixed safe list")
  void privatePurposesSafeList() {
    assertThatThrownBy(() -> override(DocumentPurpose.CV, types("text/html")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> override(DocumentPurpose.SUPPLEMENTARY_DOCUMENT, types("image/svg+xml")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            override(
                DocumentPurpose.CV,
                new UploadPolicyOverride(java.util.Arrays.asList((String) null), null, null, null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(
            override(DocumentPurpose.CV, types(UploadPolicyCatalog.PDF, UploadPolicyCatalog.PNG))
                .forPurpose(DocumentPurpose.CV)
                .allowedContentTypes())
        .containsExactly(UploadPolicyCatalog.PDF, UploadPolicyCatalog.PNG);
  }

  @Test
  @DisplayName("a size above the array limit is refused; the limit itself is accepted")
  void sizeLimit() {
    long limit = UploadPolicyCatalog.MAX_SIZE_LIMIT;
    assertThatThrownBy(() ->
            override(DocumentPurpose.CV, new UploadPolicyOverride(null, null, limit + 1, null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(
            override(DocumentPurpose.CV, new UploadPolicyOverride(null, null, limit, null))
                .forPurpose(DocumentPurpose.CV)
                .maxSizeBytes())
        .isEqualTo(limit);
    assertThat(limit).isEqualTo(Integer.MAX_VALUE - 1L);
  }
}
