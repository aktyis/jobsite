package org.jobsite.taxonomy.domain.model;

import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.Identifier;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Code of a reference-list item (BC-02 §5.4): the Foundations K-11 format (trimmed, 1..64
 * characters, {@code ^[A-Za-z0-9][A-Za-z0-9._:/-]*$}), unique within its list.
 *
 * @param value the code
 */
public record ReferenceCode(String value) implements Identifier {

  /** Maximum length (K-11). */
  public static final int MAX_LENGTH = 64;

  private static final Pattern FORMAT = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._:/-]*$");

  /** Rejects an invalid code with {@link IllegalArgumentException}. */
  public ReferenceCode {
    if (!isValid(value)) {
      throw new IllegalArgumentException("invalid reference code: " + value);
    }
  }

  /** Trims and validates; failure {@code TAXONOMY_INVALID_CODE}. */
  public static Result<ReferenceCode> of(String value) {
    String code = value == null ? null : value.strip();
    return isValid(code)
        ? Result.success(new ReferenceCode(code))
        : Result.failure(TaxonomyErrors.invalidCode());
  }

  private static boolean isValid(String code) {
    return code != null
        && !code.isEmpty()
        && code.length() <= MAX_LENGTH
        && FORMAT.matcher(code).matches();
  }

  @Override
  public String toString() {
    return value;
  }
}
