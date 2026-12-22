package org.jobsite.jobposting.acceptance.support;

/** Error codes of package §10 (prefix {@code JOB_POSTING_}), spelled exactly as the package. */
public final class Codes {

  public static final String NOT_EMPLOYER_MEMBER = "JOB_POSTING_NOT_EMPLOYER_MEMBER";
  public static final String NOT_OWNER = "JOB_POSTING_NOT_OWNER";
  public static final String NOT_FOUND = "JOB_POSTING_NOT_FOUND";
  public static final String VALIDATION_FAILED = "JOB_POSTING_VALIDATION_FAILED";
  public static final String LOCATION_REQUIRED = "JOB_POSTING_LOCATION_REQUIRED";
  public static final String GENDER_JUSTIFICATION_REQUIRED =
      "JOB_POSTING_GENDER_JUSTIFICATION_REQUIRED";
  public static final String INVALID_REFERENCE_CODE = "JOB_POSTING_INVALID_REFERENCE_CODE";
  public static final String SUSPENDED_LOCKED = "JOB_POSTING_SUSPENDED_LOCKED";
  public static final String INVALID_TRANSITION = "JOB_POSTING_INVALID_TRANSITION";
  public static final String SCHEMA_ORG_NONCOMPLIANT = "JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT";
  public static final String CONCURRENT_MODIFICATION = "JOB_POSTING_CONCURRENT_MODIFICATION";
  public static final String DEADLINE_NOT_IN_FUTURE = "JOB_POSTING_DEADLINE_NOT_IN_FUTURE";
  public static final String INACTIVE_TAXONOMY_CODE = "JOB_POSTING_INACTIVE_TAXONOMY_CODE";
  public static final String DEADLINE_NOT_LATER = "JOB_POSTING_DEADLINE_NOT_LATER";
  public static final String DEADLINE_NOT_PASSED = "JOB_POSTING_DEADLINE_NOT_PASSED";
  public static final String REASON_REQUIRED = "JOB_POSTING_REASON_REQUIRED";
  public static final String PARTNER_POSTING_ARCHIVED = "JOB_POSTING_PARTNER_POSTING_ARCHIVED";
  public static final String UNSUPPORTED_GROUPING = "JOB_POSTING_UNSUPPORTED_GROUPING";

  private Codes() {}
}
