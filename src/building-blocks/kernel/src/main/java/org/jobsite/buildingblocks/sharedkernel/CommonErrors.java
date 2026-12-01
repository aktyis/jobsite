package org.jobsite.buildingblocks.sharedkernel;

import org.jobsite.buildingblocks.domain.Error;

/** Reserved {@code COMMON_*} codes of the shared-kernel value objects (Foundations §9.2). */
final class CommonErrors {

  static final String INVALID_ID = "COMMON_INVALID_ID";
  static final String INVALID_TAXONOMY_CODE = "COMMON_INVALID_TAXONOMY_CODE";
  static final String UNSUPPORTED_LANGUAGE = "COMMON_UNSUPPORTED_LANGUAGE";
  static final String LOCALIZED_TEXT_INCOMPLETE = "COMMON_LOCALIZED_TEXT_INCOMPLETE";
  static final String INVALID_LOCATION = "COMMON_INVALID_LOCATION";
  static final String INVALID_SALARY_RANGE = "COMMON_INVALID_SALARY_RANGE";
  static final String INVALID_EXPERIENCE_RANGE = "COMMON_INVALID_EXPERIENCE_RANGE";

  private CommonErrors() {}

  static Error validation(String code, String message) {
    return Error.validation(code, message);
  }
}
