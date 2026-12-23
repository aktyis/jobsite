package org.jobsite.buildingblocks.sharedkernel;

import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * Bilingual reference-data text (K-14, TD §3): both languages are required.
 *
 * @param ar Arabic text, not blank
 * @param en English text, not blank
 */
public record LocalizedText(String ar, String en) implements ValueObject {

  /** Rejects a blank or missing text with {@link IllegalArgumentException}. */
  public LocalizedText {
    if (!complete(ar, en)) {
      throw new IllegalArgumentException("localized text needs both 'ar' and 'en'");
    }
  }

  /** Both texts required; failure {@code COMMON_LOCALIZED_TEXT_INCOMPLETE}. */
  public static Result<LocalizedText> of(String ar, String en) {
    if (!complete(ar, en)) {
      return Result.failure(
          Error.validation(
              CommonErrors.LOCALIZED_TEXT_INCOMPLETE, "Arabic and English texts are required."));
    }
    return Result.success(new LocalizedText(ar, en));
  }

  /** The text in the given language. */
  public String in(Language language) {
    return switch (language) {
      case AR -> ar;
      case EN -> en;
    };
  }

  private static boolean complete(String ar, String en) {
    return ar != null && !ar.isBlank() && en != null && !en.isBlank();
  }
}
