package org.jobsite.buildingblocks.sharedkernel;

import org.jobsite.buildingblocks.domain.Identifier;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Code of a training programme in the taxonomy (BC-02).
 *
 * <p>K-11: {@link #of(String)} trims the input, then requires a non-blank code of at most 64
 * characters matching {@code ^[A-Za-z0-9][A-Za-z0-9._:/-]*$}; equality is by the exact (trimmed)
 * value. BC-02 may tighten the format for codes it creates, never loosen it.
 *
 * @param value the code
 */
public record TrainingProgramCode(String value) implements Identifier {

  /** Rejects an invalid code with {@link IllegalArgumentException}. */
  public TrainingProgramCode {
    TaxonomyCodes.require(value, "TrainingProgramCode");
  }

  /** Trims and validates; failure {@code COMMON_INVALID_TAXONOMY_CODE}. */
  public static Result<TrainingProgramCode> of(String value) {
    return TaxonomyCodes.parse(value, "TrainingProgramCode", TrainingProgramCode::new);
  }

  @Override
  public String toString() {
    return value;
  }
}
