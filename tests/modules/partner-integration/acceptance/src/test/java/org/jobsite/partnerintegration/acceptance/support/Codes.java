package org.jobsite.partnerintegration.acceptance.support;

/**
 * Error codes of package §10 (prefix {@code PARTNER_INTEGRATION_}), spelled exactly as the package,
 * plus the row-only code {@code ROW_FAILED} (Q-BC08-P10) and the kernel {@code COMMON_FORBIDDEN}.
 */
public final class Codes {

  public static final String VALIDATION_FAILED = "PARTNER_INTEGRATION_VALIDATION_FAILED";
  public static final String DUPLICATE_WEBSITE = "PARTNER_INTEGRATION_DUPLICATE_WEBSITE";
  public static final String USER_ALREADY_PARTNER = "PARTNER_INTEGRATION_USER_ALREADY_PARTNER";
  public static final String NOT_FOUND = "PARTNER_INTEGRATION_NOT_FOUND";
  public static final String NOT_MOL_RECOMMENDED = "PARTNER_INTEGRATION_NOT_MOL_RECOMMENDED";
  public static final String INVALID_TRANSITION = "PARTNER_INTEGRATION_INVALID_TRANSITION";
  public static final String REASON_REQUIRED = "PARTNER_INTEGRATION_REASON_REQUIRED";
  public static final String NOT_PARTNER_USER = "PARTNER_INTEGRATION_NOT_PARTNER_USER";
  public static final String DUPLICATE_STANDARD_FIELD =
      "PARTNER_INTEGRATION_DUPLICATE_STANDARD_FIELD";
  public static final String MAPPING_NOT_FOUND = "PARTNER_INTEGRATION_MAPPING_NOT_FOUND";
  public static final String REQUIRED_FIELDS_UNMAPPED =
      "PARTNER_INTEGRATION_REQUIRED_FIELDS_UNMAPPED";
  public static final String PARTNER_NOT_APPROVED = "PARTNER_INTEGRATION_PARTNER_NOT_APPROVED";
  public static final String NO_ACTIVE_MAPPING = "PARTNER_INTEGRATION_NO_ACTIVE_MAPPING";
  public static final String FILE_UNREADABLE = "PARTNER_INTEGRATION_FILE_UNREADABLE";
  public static final String FILE_TOO_LARGE = "PARTNER_INTEGRATION_FILE_TOO_LARGE";
  public static final String IMPORT_RUN_NOT_FOUND = "PARTNER_INTEGRATION_IMPORT_RUN_NOT_FOUND";

  // Row-only codes (stored in import_row_error, never an HTTP status; plan rule 6).
  public static final String TRANSFORM_FAILED = "PARTNER_INTEGRATION_TRANSFORM_FAILED";
  public static final String SCHEMA_ORG_NONCOMPLIANT =
      "PARTNER_INTEGRATION_SCHEMA_ORG_NONCOMPLIANT";
  public static final String BACKLINK_MISSING = "PARTNER_INTEGRATION_BACKLINK_MISSING";
  public static final String IDENTIFIER_MISSING = "PARTNER_INTEGRATION_IDENTIFIER_MISSING";
  public static final String ROW_FAILED = "PARTNER_INTEGRATION_ROW_FAILED";

  /** Kernel code: {@code ignoreUnchangedHash = true} by a non-ADMIN (Q-SAGA-06). */
  public static final String COMMON_FORBIDDEN = "COMMON_FORBIDDEN";

  private Codes() {}
}
