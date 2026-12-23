package org.jobsite.identityaccess.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * One page of access-log entries, newest first (the domain-side page; the application maps it to
 * the kernel {@code Page} for the contracts view).
 *
 * @param items the entries of this page
 * @param page zero-based page number
 * @param size requested page size
 * @param totalItems number of matching entries over all pages
 */
public record AccessLogPage(List<AccessLogEntry> items, int page, int size, long totalItems) {

  public AccessLogPage {
    Objects.requireNonNull(items, "items");
    items = List.copyOf(items);
  }
}
