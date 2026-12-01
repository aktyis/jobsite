package org.jobsite.buildingblocks.infrastructure.web;

/** Reserved kernel and HTTP-layer error codes (Foundations §9.2). */
public final class CommonCodes {

  public static final String VALIDATION_FAILED = "COMMON_VALIDATION_FAILED";
  public static final String MALFORMED_REQUEST = "COMMON_MALFORMED_REQUEST";
  public static final String UNAUTHENTICATED = "COMMON_UNAUTHENTICATED";
  public static final String FORBIDDEN = "COMMON_FORBIDDEN";
  public static final String MFA_REQUIRED = "COMMON_MFA_REQUIRED";
  public static final String NOT_FOUND = "COMMON_NOT_FOUND";
  public static final String CONCURRENT_MODIFICATION = "COMMON_CONCURRENT_MODIFICATION";
  public static final String UNSUPPORTED_MEDIA_TYPE = "COMMON_UNSUPPORTED_MEDIA_TYPE";
  public static final String METHOD_NOT_ALLOWED = "COMMON_METHOD_NOT_ALLOWED";
  public static final String PAYLOAD_TOO_LARGE = "COMMON_PAYLOAD_TOO_LARGE";
  public static final String INTERNAL_ERROR = "COMMON_INTERNAL_ERROR";

  private CommonCodes() {}
}
