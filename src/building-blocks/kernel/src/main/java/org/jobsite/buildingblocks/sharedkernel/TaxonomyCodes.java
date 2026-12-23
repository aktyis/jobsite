package org.jobsite.buildingblocks.sharedkernel;

import java.util.function.Function;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Format rule of the taxonomy codes (K-11, decided G-XQ-23): non-blank, at most 64 characters,
 * {@code ^[A-Za-z0-9][A-Za-z0-9._:/-]*$} (allows {@code /} for ESCO URIs and {@code .} for
 * ISCO-08).
 */
final class TaxonomyCodes {

  static final int MAX_LENGTH = 64;
  private static final Pattern FORMAT = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._:/-]*$");

  private TaxonomyCodes() {}

  static boolean isValid(String code) {
    return code != null
        && !code.isBlank()
        && code.length() <= MAX_LENGTH
        && FORMAT.matcher(code).matches();
  }

  /** Canonical-constructor check: {@link IllegalArgumentException} for an invalid code. */
  static void require(String code, String typeName) {
    if (!isValid(code)) {
      throw new IllegalArgumentException(
          typeName + " must be 1.." + MAX_LENGTH + " chars matching " + FORMAT + ", was " + code);
    }
  }

  /** {@code of(String)}: trims, then validates; failure {@code COMMON_INVALID_TAXONOMY_CODE}. */
  static <T> Result<T> parse(String input, String typeName, Function<String, T> constructor) {
    String code = input == null ? null : input.strip();
    if (!isValid(code)) {
      return Result.failure(
          Error.validation(
              CommonErrors.INVALID_TAXONOMY_CODE, typeName + " is not a valid taxonomy code."));
    }
    return Result.success(constructor.apply(code));
  }
}
