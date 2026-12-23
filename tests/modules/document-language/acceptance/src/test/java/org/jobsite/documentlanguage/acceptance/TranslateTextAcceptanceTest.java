package org.jobsite.documentlanguage.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.documentlanguage.acceptance.support.Codes.SAME_LANGUAGE;
import static org.jobsite.documentlanguage.acceptance.support.Codes.TEXT_TOO_LONG;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertSuccess;

import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness;
import org.jobsite.documentlanguage.contracts.api.TranslatedTextView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S6 — TranslateText through {@code Translator.translate} (INV-09; AC-09). */
@Tag("BC-03")
class TranslateTextAcceptanceTest {

  private static final String SOURCE = "مطور برمجيات";

  private final DocumentLanguageHarness dls = new DocumentLanguageHarness();

  @Test
  @DisplayName(
      "T-BC03-A10 AC-BC03-09 translate(\"مطور برمجيات\", AR, EN) with the stub engine succeeds with the source text, textLanguage=AR, requestedTarget=EN, translated=false")
  void stubEngine() {
    TranslatedTextView view =
        assertSuccess(dls.translator.translate(SOURCE, Language.AR, Language.EN));

    assertThat(view.text()).isEqualTo(SOURCE);
    assertThat(view.textLanguage()).isEqualTo(Language.AR);
    assertThat(view.requestedTarget()).isEqualTo(Language.EN);
    assertThat(view.translated()).isFalse();
  }

  @Test
  @DisplayName("T-BC03-A11 AC-BC03-09 translate(text, AR, AR) fails with SAME_LANGUAGE")
  void sameLanguage() {
    assertFailure(
        dls.translator.translate(SOURCE, Language.AR, Language.AR),
        SAME_LANGUAGE,
        ErrorKind.VALIDATION);
  }

  @Test
  @DisplayName("T-BC03-A11 AC-BC03-09 a text of 20,001 characters fails with TEXT_TOO_LONG")
  void tooLong() {
    assertFailure(
        dls.translator.translate("a".repeat(20_001), Language.EN, Language.AR),
        TEXT_TOO_LONG,
        ErrorKind.VALIDATION);
  }

  @Test
  @DisplayName("AC-BC03-09 a text of exactly 20,000 characters is accepted")
  void atLimit() {
    assertSuccess(dls.translator.translate("a".repeat(20_000), Language.EN, Language.AR));
  }

  @Test
  @DisplayName(
      "T-BC03-A17 AC-BC03-09 with an engine that returns (text', true): translated=true, textLanguage=EN")
  void realTranslation() {
    dls.translation.translatesTo("Software developer");

    TranslatedTextView view =
        assertSuccess(dls.translator.translate(SOURCE, Language.AR, Language.EN));

    assertThat(view.text()).isEqualTo("Software developer");
    assertThat(view.textLanguage()).isEqualTo(Language.EN);
    assertThat(view.requestedTarget()).isEqualTo(Language.EN);
    assertThat(view.translated()).isTrue();
  }

  @Test
  @DisplayName(
      "AC-BC03-09 INV-BC03-09 an engine failure is not an error: source text, textLanguage=source, translated=false (TRANSLATION_UNAVAILABLE retired)")
  void engineFailureFallsBack() {
    dls.translation.fails();

    TranslatedTextView view =
        assertSuccess(dls.translator.translate(SOURCE, Language.AR, Language.EN));

    assertThat(view.text()).isEqualTo(SOURCE);
    assertThat(view.textLanguage()).isEqualTo(Language.AR);
    assertThat(view.translated()).isFalse();
  }

  @Test
  @DisplayName(
      "AC-BC03-09 INV-BC03-09 an engine exception also falls back to the source text with translated=false")
  void engineExceptionFallsBack() {
    dls.translation.throwsException();

    TranslatedTextView view =
        assertSuccess(dls.translator.translate(SOURCE, Language.AR, Language.EN));

    assertThat(view.text()).isEqualTo(SOURCE);
    assertThat(view.textLanguage()).isEqualTo(Language.AR);
    assertThat(view.translated()).isFalse();
  }
}
