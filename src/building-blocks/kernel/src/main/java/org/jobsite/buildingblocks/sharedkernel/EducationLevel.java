package org.jobsite.buildingblocks.sharedkernel;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * An education level from ordered reference data (K-18, TD §3). Ordering and {@link #isAtLeast} use
 * the rank only; equality uses code and rank.
 *
 * @param code reference-data code, not blank
 * @param rank position in the ordered list, at least 0
 */
public record EducationLevel(String code, int rank)
    implements ValueObject, Comparable<EducationLevel> {

  /** Rejects a missing/blank code or a negative rank. */
  public EducationLevel {
    Objects.requireNonNull(code, "code");
    if (code.isBlank()) {
      throw new IllegalArgumentException("education level code must not be blank");
    }
    if (rank < 0) {
      throw new IllegalArgumentException("education level rank must be >= 0, was " + rank);
    }
  }

  /** {@code true} if this level's rank is at least the other's. */
  public boolean isAtLeast(EducationLevel other) {
    return rank >= other.rank;
  }

  @Override
  public int compareTo(EducationLevel other) {
    return Integer.compare(rank, other.rank);
  }
}
