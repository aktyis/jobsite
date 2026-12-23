package org.jobsite.buildingblocks.sharedkernel;

import java.util.Locale;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Supported content languages (K-13). */
public enum Language implements ValueObject {
  /** Arabic. */
  AR,
  /** English. */
  EN;

  /** Case-insensitive {@code ar}/{@code en}; failure {@code COMMON_UNSUPPORTED_LANGUAGE}. */
  public static Result<Language> of(String code) {
    if (code != null) {
      switch (code.toLowerCase(Locale.ROOT)) {
        case "ar" -> {
          return Result.success(AR);
        }
        case "en" -> {
          return Result.success(EN);
        }
        default -> {
          // unsupported, below
        }
      }
    }
    return Result.failure(
        Error.validation(CommonErrors.UNSUPPORTED_LANGUAGE, "Language must be 'ar' or 'en'."));
  }
}
