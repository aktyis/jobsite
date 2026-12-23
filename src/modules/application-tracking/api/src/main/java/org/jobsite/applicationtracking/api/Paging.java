package org.jobsite.applicationtracking.api;

import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;

/** Page parameters: {@code page >= 0}, {@code 1 <= size <= 100}. */
final class Paging {

  static final int MAX_SIZE = 100;

  private Paging() {}

  static void check(int page, int size) {
    if (page < 0 || size < 1 || size > MAX_SIZE) {
      throw new ResultFailureException(
          Error.validation(
              CommonCodes.VALIDATION_FAILED, "page must be >= 0 and size 1 to " + MAX_SIZE));
    }
  }
}
