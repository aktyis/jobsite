package org.jobsite.buildingblocks.contracts;

import java.util.List;
import java.util.Objects;

/**
 * A page of results in {@code contracts.api} (XR-30); same shape as REST collections (Foundations
 * §3.6). K-32: {@code page >= 0}, {@code size >= 1}, {@code totalItems >= 0}, items required and
 * copied to an unmodifiable list.
 *
 * @param items the items of this page
 * @param page zero-based page number
 * @param size requested page size
 * @param totalItems total number of items across all pages
 * @param <T> item type
 */
public record Page<T>(List<T> items, int page, int size, long totalItems) {

  /** Validates and copies (K-32). */
  public Page {
    Objects.requireNonNull(items, "items");
    if (page < 0) {
      throw new IllegalArgumentException("page must be >= 0, was " + page);
    }
    if (size < 1) {
      throw new IllegalArgumentException("size must be >= 1, was " + size);
    }
    if (totalItems < 0) {
      throw new IllegalArgumentException("totalItems must be >= 0, was " + totalItems);
    }
    items = List.copyOf(items);
  }

  /** A page without items and {@code totalItems = 0}. */
  public static <T> Page<T> empty(int page, int size) {
    return new Page<>(List.of(), page, size, 0);
  }
}
