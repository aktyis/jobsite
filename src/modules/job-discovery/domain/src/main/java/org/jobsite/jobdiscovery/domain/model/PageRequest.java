package org.jobsite.jobdiscovery.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** A 0-based page; the size is checked by {@link #isValid(int)}, not by the constructor. */
public record PageRequest(int page, int size) implements ValueObject {

  /** Smallest page size. */
  public static final int MIN_SIZE = 1;

  /** True for a page index of at least 0 and a size from 1 to {@code maxSize}. */
  public boolean isValid(int maxSize) {
    return page >= 0 && size >= MIN_SIZE && size <= maxSize;
  }

  /** Offset of the first item of the page. */
  public int offset() {
    return page * size;
  }
}
