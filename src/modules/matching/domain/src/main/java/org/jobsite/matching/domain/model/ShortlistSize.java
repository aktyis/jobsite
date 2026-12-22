package org.jobsite.matching.domain.model;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Maximum number of generated shortlist entries (1..1000, default 100). */
public record ShortlistSize(int value) implements ValueObject {

  public static final int MIN = 1;
  public static final int MAX = 1000;
  public static final int DEFAULT = 100;

  public ShortlistSize {
    if (value < MIN || value > MAX) {
      throw new IllegalArgumentException("shortlist size must be 1..1000, was " + value);
    }
  }

  public static Result<ShortlistSize> of(int value) {
    if (value < MIN || value > MAX) {
      return Result.failure(MatchingErrors.invalidShortlistSize());
    }
    return Result.success(new ShortlistSize(value));
  }
}
