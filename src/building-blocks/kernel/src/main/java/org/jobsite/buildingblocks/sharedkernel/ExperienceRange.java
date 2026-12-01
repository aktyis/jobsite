package org.jobsite.buildingblocks.sharedkernel;

import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * Years of experience (K-17): bounds nullable, at least 0, {@code min <= max}.
 *
 * @param minYears lower bound or {@code null}
 * @param maxYears upper bound or {@code null}
 */
public record ExperienceRange(Integer minYears, Integer maxYears) implements ValueObject {

  /** Rejects invalid bounds with {@link IllegalArgumentException}. */
  public ExperienceRange {
    if (!valid(minYears, maxYears)) {
      throw new IllegalArgumentException("invalid experience range " + minYears + ".." + maxYears);
    }
  }

  /** Validates; failure {@code COMMON_INVALID_EXPERIENCE_RANGE}. */
  public static Result<ExperienceRange> of(Integer minYears, Integer maxYears) {
    if (!valid(minYears, maxYears)) {
      return Result.failure(
          Error.validation(
              CommonErrors.INVALID_EXPERIENCE_RANGE,
              "Experience years must not be negative and the minimum must not exceed the"
                  + " maximum."));
    }
    return Result.success(new ExperienceRange(minYears, maxYears));
  }

  private static boolean valid(Integer min, Integer max) {
    if (min != null && min < 0) {
      return false;
    }
    if (max != null && max < 0) {
      return false;
    }
    return min == null || max == null || min <= max;
  }
}
