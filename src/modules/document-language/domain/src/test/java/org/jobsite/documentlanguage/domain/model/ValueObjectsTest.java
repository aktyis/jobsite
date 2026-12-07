package org.jobsite.documentlanguage.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-03")
class ValueObjectsTest {

  @Test
  @DisplayName(
      "ExtractedText.requireText: blank text (any method) is EXTRACTION_FAILED; toString hides text")
  void extractedText() {
    assertThat(new ExtractedText("", ExtractionMethod.OCR).requireText().error().code())
        .isEqualTo(DocumentLanguageErrors.EXTRACTION_FAILED);
    assertThat(new ExtractedText("  ", ExtractionMethod.NATIVE).requireText().isFailure()).isTrue();
    ExtractedText t = new ExtractedText("secret words", ExtractionMethod.NATIVE);
    assertThat(t.requireText().value()).isSameAs(t);
    assertThat(t.toString()).doesNotContain("secret").contains("NATIVE");
  }

  @Test
  @DisplayName("INV-BC03-09 TranslatedText: translated iff textLanguage = target")
  void translatedText() {
    TranslatedText real = TranslatedText.translation("dev", Language.EN);
    assertThat(real.translated()).isTrue();
    assertThat(real.textLanguage()).isEqualTo(Language.EN);
    TranslatedText none = TranslatedText.untranslated("مطور", Language.AR, Language.EN);
    assertThat(none.translated()).isFalse();
    assertThat(none.textLanguage()).isEqualTo(Language.AR);
    assertThat(none.requestedTarget()).isEqualTo(Language.EN);
    assertThat(none.toString()).doesNotContain("مطور");
    assertThatThrownBy(() -> new TranslatedText("x", Language.AR, Language.EN, true))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new TranslatedText("x", Language.EN, Language.EN, false))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("UploadPolicy rejects an empty type list and non-positive limits")
  void uploadPolicyInvariants() {
    assertThatThrownBy(() -> new UploadPolicy(DocumentPurpose.CV, List.of(), List.of(), 1, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new UploadPolicy(DocumentPurpose.CV, List.of("a/b"), List.of(), 0, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new UploadPolicy(DocumentPurpose.CV, List.of("a/b"), List.of(), 1, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(UploadPolicy.baseType(" Image/PNG ; q=1")).isEqualTo("image/png");
  }

  @Test
  @DisplayName("error catalogue: kinds per Q-BC03-PL-01")
  void errorKinds() {
    assertThat(DocumentLanguageErrors.storageUnavailable().kind().name()).isEqualTo("UNAVAILABLE");
    assertThat(DocumentLanguageErrors.notPublic().kind().name()).isEqualTo("FORBIDDEN");
    assertThat(DocumentLanguageErrors.signedUrlInvalid().kind().name()).isEqualTo("FORBIDDEN");
    assertThat(DocumentLanguageErrors.signedUrlExpired().code())
        .isEqualTo(DocumentLanguageErrors.SIGNED_URL_EXPIRED);
    assertThat(DocumentLanguageErrors.unknownPurpose().kind().name()).isEqualTo("NOT_FOUND");
    assertThat(DocumentLanguageErrors.emptyFile().kind().name()).isEqualTo("VALIDATION");
    assertThat(DocumentLanguageErrors.textTooLong(20_000).message()).contains("20000");
    assertThat(DocumentLanguageErrors.sameLanguage().code())
        .isEqualTo(DocumentLanguageErrors.SAME_LANGUAGE);
  }
}
