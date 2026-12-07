package org.jobsite.documentlanguage.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Result of a translation request (package §5.3, INV-BC03-09): it always states the language of
 * {@code text} and whether it is a translation. A real translation is in the requested target
 * language; an untranslated result carries the source text in the source language, which is never
 * the target.
 *
 * @param text the returned text
 * @param textLanguage language of {@code text}
 * @param requestedTarget the language that was asked for
 * @param translated whether {@code text} is a translation
 */
public record TranslatedText(
    String text, Language textLanguage, Language requestedTarget, boolean translated)
    implements ValueObject {

  public TranslatedText {
    Objects.requireNonNull(text, "text");
    Objects.requireNonNull(textLanguage, "textLanguage");
    Objects.requireNonNull(requestedTarget, "requestedTarget");
    if (translated != (textLanguage == requestedTarget)) {
      throw new IllegalArgumentException(
          "a translation is in the target language; an untranslated text is not (INV-BC03-09)");
    }
  }

  /** A real translation into {@code target}. */
  public static TranslatedText translation(String text, Language target) {
    return new TranslatedText(text, target, target, true);
  }

  /** No translation available: the source text tagged with its own language. */
  public static TranslatedText untranslated(
      String source, Language sourceLanguage, Language target) {
    return new TranslatedText(source, sourceLanguage, target, false);
  }

  /** Hides the text (INV-BC03-08). */
  @Override
  public String toString() {
    return "TranslatedText[textLanguage="
        + textLanguage
        + ", requestedTarget="
        + requestedTarget
        + ", translated="
        + translated
        + "]";
  }
}
