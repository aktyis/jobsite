package org.jobsite.buildingblocks.sharedkernel;

import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * Version of a published taxonomy release (K-12; used in #36 payloads, G-XQ-44).
 *
 * @param value the version, at least 1
 */
public record TaxonomyVersion(long value) implements ValueObject, Comparable<TaxonomyVersion> {

  /** Rejects values below 1 with {@link IllegalArgumentException}. */
  public TaxonomyVersion {
    if (value < 1) {
      throw new IllegalArgumentException("taxonomy version must be >= 1, was " + value);
    }
  }

  /** The following version ({@code value + 1}). */
  public TaxonomyVersion next() {
    return new TaxonomyVersion(Math.addExact(value, 1L));
  }

  @Override
  public int compareTo(TaxonomyVersion other) {
    return Long.compare(value, other.value);
  }
}
