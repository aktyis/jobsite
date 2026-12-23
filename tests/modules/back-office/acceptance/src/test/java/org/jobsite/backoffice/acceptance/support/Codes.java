package org.jobsite.backoffice.acceptance.support;

/** Error codes as the tests assert them (package §10 / §12 and slice plan rule 9). */
public final class Codes {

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

  // codes of the owners, as the fakes return them
  public static final String IAM_NOT_FOUND = "IDENTITY_ACCESS_ACCOUNT_NOT_FOUND";
  public static final String IAM_UNAVAILABLE = "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE";
  public static final String EMP_INVALID_TRANSITION = "EMPLOYER_VERIFICATION_INVALID_TRANSITION";
  public static final String EMPLOYER_INVALID_TRANSITION = "EMPLOYER_INVALID_TRANSITION";
  public static final String EMP_DOCUMENT_NOT_FOUND = "EMPLOYER_DOCUMENT_NOT_FOUND";
  public static final String JOB_INVALID_TRANSITION = "JOB_POSTING_INVALID_TRANSITION";
  public static final String TAXONOMY_EMPTY = "TAXONOMY_CHANGE_SET_EMPTY";

  private Codes() {}
}
