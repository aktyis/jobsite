package org.jobsite.buildingblocks.sharedkernel;

import org.jobsite.buildingblocks.domain.Identifier;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Code of an occupation in the taxonomy (BC-02), e.g. an ISCO-08 code.
 *
 * <p>K-11: {@link #of(String)} trims the input, then requires a non-blank code of at most 64
 * characters matching {@code ^[A-Za-z0-9][A-Za-z0-9._:/-]*$}; equality is by the exact (trimmed)
 * value. BC-02 may tighten the format for codes it creates, never loosen it.
 *
 * @param value the code
 */
public record OccupationCode(String value) implements Identifier {

  /** Rejects an invalid code with {@link IllegalArgumentException}. */
  public OccupationCode {
    TaxonomyCodes.require(value, "OccupationCode");
  }

  /** Trims and validates; failure {@code COMMON_INVALID_TAXONOMY_CODE}. */
  public static Result<OccupationCode> of(String value) {
    return TaxonomyCodes.parse(value, "OccupationCode", OccupationCode::new);
  }

  @Override
  public String toString() {
    return value;
  }
}
