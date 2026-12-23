package org.jobsite.backoffice.acceptance.support;

import java.util.List;
import org.jobsite.backoffice.domain.model.PagedItems;

/** Page arithmetic of the list fakes. */
final class Slices {

  private Slices() {}

  static <T> PagedItems<T> page(List<T> all, int page, int size) {
    int from = Math.min(page * size, all.size());
    int to = Math.min(from + size, all.size());
    return new PagedItems<>(all.subList(from, to), all.size());
  }
}
