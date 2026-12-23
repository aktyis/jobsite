package org.jobsite.buildingblocks.sharedkernel;

import org.jobsite.buildingblocks.domain.Identifier;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Code of a skill in the taxonomy (BC-02), e.g. an ESCO skill URI.
 *
 * <p>K-11: {@link #of(String)} trims the input, then requires a non-blank code of at most 64
 * characters matching {@code ^[A-Za-z0-9][A-Za-z0-9._:/-]*$}; equality is by the exact (trimmed)
 * value. BC-02 may tighten the format for codes it creates, never loosen it.
 *
 * @param value the code
 */
public record SkillCode(String value) implements Identifier {

  /** Rejects an invalid code with {@link IllegalArgumentException}. */
  public SkillCode {
    TaxonomyCodes.require(value, "SkillCode");
  }

  /** Trims and validates; failure {@code COMMON_INVALID_TAXONOMY_CODE}. */
  public static Result<SkillCode> of(String value) {
    return TaxonomyCodes.parse(value, "SkillCode", SkillCode::new);
  }

  @Override
  public String toString() {
    return value;
  }
}
