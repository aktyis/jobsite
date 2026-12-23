package org.jobsite.backoffice.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * One page of items and the total of the whole result. The domain never sees the kernel {@code
 * Page} (R01); the query handlers build it.
 */
public record PagedItems<T>(List<T> items, long totalItems) {

  public PagedItems {
    Objects.requireNonNull(items, "items");
    if (totalItems < 0) {
      throw new IllegalArgumentException("totalItems must be >= 0, was " + totalItems);
    }
    items = List.copyOf(items);
  }
}
