package org.jobsite.backoffice.domain.model;

import org.jobsite.buildingblocks.domain.Error;

/** Error catalogue of BC-14 (package 10 and 12, slice plan rule 9). */
public final class BackOfficeErrors {

  /** Same code as the kernel mapping of an optimistic-lock conflict (409). */
  public static final String CONCURRENT_MODIFICATION = "COMMON_CONCURRENT_MODIFICATION";

  public static final String MFA_REQUIRED = "COMMON_MFA_REQUIRED";
  public static final String FORBIDDEN = "COMMON_FORBIDDEN";
  public static final String REASON_REQUIRED = "BACK_OFFICE_REASON_REQUIRED";
  public static final String REASON_TOO_LONG = "BACK_OFFICE_REASON_TOO_LONG";
  public static final String REASON_CODE_REQUIRED = "BACK_OFFICE_REASON_CODE_REQUIRED";
  public static final String INVALID_PAGE = "BACK_OFFICE_INVALID_PAGE";
  public static final String INVALID_DATE_RANGE = "BACK_OFFICE_INVALID_DATE_RANGE";
  public static final String UPSTREAM_UNAVAILABLE = "BACK_OFFICE_UPSTREAM_UNAVAILABLE";
  public static final String AUDIT_FAILED = "BACK_OFFICE_AUDIT_FAILED";
  public static final String NOT_IN_QUEUE = "BACK_OFFICE_NOT_IN_QUEUE";
  public static final String POSTING_NOT_FOUND = "BACK_OFFICE_POSTING_NOT_FOUND";
  public static final String REPORT_NOT_AVAILABLE = "BACK_OFFICE_REPORT_NOT_AVAILABLE";
  public static final String SETTING_NOT_FOUND = "BACK_OFFICE_SETTING_NOT_FOUND";
  public static final String SETTING_VALUE_INVALID = "BACK_OFFICE_SETTING_VALUE_INVALID";
  public static final String SETTING_CONSTRAINT_VIOLATION =
      "BACK_OFFICE_SETTING_CONSTRAINT_VIOLATION";
  public static final String SETTING_KEY_INVALID = "BACK_OFFICE_SETTING_KEY_INVALID";

  private BackOfficeErrors() {}

  public static Error mfaRequired() {
    return Error.forbidden(MFA_REQUIRED, "Multi-factor authentication is required.");
  }

  public static Error forbidden() {
    return Error.forbidden(FORBIDDEN, "Access is denied.");
  }

  public static Error reasonRequired() {
    return Error.validation(REASON_REQUIRED, "A reason is required.");
  }

  public static Error reasonTooLong() {
    return Error.validation(REASON_TOO_LONG, "The reason is limited to 1000 characters.");
  }

  public static Error reasonCodeRequired() {
    return Error.validation(REASON_CODE_REQUIRED, "A reason code is required.");
  }

  public static Error invalidPage() {
    return Error.validation(INVALID_PAGE, "Page must be >= 0 and size between 1 and 100.");
  }

  public static Error invalidDateRange() {
    return Error.validation(INVALID_DATE_RANGE, "The date range is invalid.");
  }

  public static Error upstreamUnavailable() {
    return Error.unavailable(UPSTREAM_UNAVAILABLE, "A dependent module is not available.");
  }

  public static Error auditFailed() {
    return Error.unavailable(
        AUDIT_FAILED, "The action was carried out but its audit entry could not be written.");
  }

  public static Error notInQueue() {
    return Error.notFound(NOT_IN_QUEUE, "The employer is not in the verification queue.");
  }

  public static Error postingNotFound() {
    return Error.notFound(POSTING_NOT_FOUND, "The job posting does not exist.");
  }

  public static Error reportNotAvailable() {
    return Error.unavailable(REPORT_NOT_AVAILABLE, "This report has no data source yet.");
  }

  public static Error settingNotFound() {
    return Error.notFound(SETTING_NOT_FOUND, "The system setting does not exist.");
  }

  public static Error settingValueInvalid() {
    return Error.validation(SETTING_VALUE_INVALID, "The value does not match the setting type.");
  }

  public static Error settingConstraintViolation() {
    return Error.validation(
        SETTING_CONSTRAINT_VIOLATION, "The value violates the constraints of the setting.");
  }

  public static Error settingKeyInvalid() {
    return Error.validation(SETTING_KEY_INVALID, "The setting key is invalid.");
  }

  public static Error concurrentModification() {
    return Error.conflict(
        CONCURRENT_MODIFICATION, "The record was changed by someone else; reload and retry.");
  }
}
