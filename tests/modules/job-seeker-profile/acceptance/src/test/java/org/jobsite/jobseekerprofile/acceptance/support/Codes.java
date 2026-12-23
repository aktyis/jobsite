package org.jobsite.jobseekerprofile.acceptance.support;

/** The BC-04 error codes the acceptance tests assert (package §10, §12; Q-BC04-PL-01). */
public final class Codes {

  private static final String P = "JOB_SEEKER_PROFILE_";

  public static final String INVALID_NAME = P + "INVALID_NAME";
  public static final String INVALID_EMAIL = P + "INVALID_EMAIL";
  public static final String INVALID_MOBILE = P + "INVALID_MOBILE";
  public static final String EMAIL_TAKEN = P + "EMAIL_TAKEN";
  public static final String MOBILE_TAKEN = P + "MOBILE_TAKEN";
  public static final String PASSWORD_POLICY = P + "PASSWORD_POLICY";
  public static final String IDENTITY_UNAVAILABLE = P + "IDENTITY_UNAVAILABLE";
  public static final String NOT_FOUND = P + "NOT_FOUND";
  public static final String INVALID_TRANSITION = P + "INVALID_TRANSITION";
  public static final String NOT_ACTIVATED = P + "NOT_ACTIVATED";
  public static final String LEVEL_ORDER = P + "LEVEL_ORDER";
  public static final String LEVEL2_INCOMPLETE = P + "LEVEL2_INCOMPLETE";
  public static final String INVALID_URL = P + "INVALID_URL";
  public static final String UNKNOWN_SKILL = P + "UNKNOWN_SKILL";
  public static final String RETIRED_SKILL = P + "RETIRED_SKILL";
  public static final String UNKNOWN_OCCUPATION = P + "UNKNOWN_OCCUPATION";
  public static final String UNKNOWN_TRAINING_PROGRAM = P + "UNKNOWN_TRAINING_PROGRAM";
  public static final String INVALID_DATE_RANGE = P + "INVALID_DATE_RANGE";
  public static final String INVALID_SALARY = P + "INVALID_SALARY";
  public static final String FIELD_INVALID = P + "FIELD_INVALID";
  public static final String UNSUPPORTED_FILE_TYPE = P + "UNSUPPORTED_FILE_TYPE";
  public static final String FILE_TOO_LARGE = P + "FILE_TOO_LARGE";
  public static final String DOCUMENT_STORE_UNAVAILABLE = P + "DOCUMENT_STORE_UNAVAILABLE";
  public static final String SUGGESTION_NOT_FOUND = P + "SUGGESTION_NOT_FOUND";
  public static final String PUBLIC_LINK_REQUIRES_PUBLIC = P + "PUBLIC_LINK_REQUIRES_PUBLIC";
  public static final String PUBLIC_LINK_NOT_FOUND = P + "PUBLIC_LINK_NOT_FOUND";
  public static final String PROFILE_NOT_VISIBLE = P + "PROFILE_NOT_VISIBLE";
  public static final String DOCUMENT_NOT_FOUND = P + "DOCUMENT_NOT_FOUND";
  public static final String NOT_VISIBLE = P + "NOT_VISIBLE";
  public static final String NOT_CONFIRMED = P + "NOT_CONFIRMED";
  public static final String REASON_REQUIRED = P + "REASON_REQUIRED";
  public static final String ADMIN_DEACTIVATED = P + "ADMIN_DEACTIVATED";
  public static final String DELETION_NOT_FOUND = P + "DELETION_NOT_FOUND";

  public static final String COMMON_FORBIDDEN = "COMMON_FORBIDDEN";
  public static final String COMMON_MFA_REQUIRED = "COMMON_MFA_REQUIRED";
  public static final String COMMON_VALIDATION_FAILED = "COMMON_VALIDATION_FAILED";

  private Codes() {}
}
