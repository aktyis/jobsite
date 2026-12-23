package org.jobsite.jobdiscovery.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** A 0-based page; the size is checked by {@link #isValid(int)}, not by the constructor. */
public record PageRequest(int page, int size) implements ValueObject {

  /** Smallest page size. */
  public static final int MIN_SIZE = 1;

  /** OpenSearch {@code max_result_window}: no page may end beyond this many results. */
  public static final int MAX_WINDOW = 10_000;

  /**
   * True for a page index of at least 0, a size from 1 to {@code maxSize} and a page that ends
   * inside the result window (no overflow: computed as long).
   */
  public boolean isValid(int maxSize) {
    return page >= 0
        && size >= MIN_SIZE
        && size <= maxSize
        && (long) page * size + size <= MAX_WINDOW;
  }

  /** Offset of the first item of the page (long: a huge page index cannot overflow). */
  public long offset() {
    return (long) page * size;
  }
}
