package org.jobsite.content.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * A page of CMS results (P3-BC06-T-PAGE): the domain cannot use the kernel {@code Page} (R01).
 *
 * @param items the items of this page
 * @param page zero-based page number
 * @param size requested page size
 * @param totalItems total matches
 * @param <T> item type
 */
public record ContentPage<T>(List<T> items, int page, int size, long totalItems) {

  /** Copies the items. */
  public ContentPage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
  }
}
