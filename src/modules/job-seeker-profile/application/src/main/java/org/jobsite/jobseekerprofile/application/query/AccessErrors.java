package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.domain.Error;

/** Common access and paging errors (Foundations §3.6, §8.4). */
public final class AccessErrors {

  public static final String FORBIDDEN = "COMMON_FORBIDDEN";
  public static final String MFA_REQUIRED = "COMMON_MFA_REQUIRED";
  public static final String VALIDATION_FAILED = "COMMON_VALIDATION_FAILED";

  private AccessErrors() {}

  public static Error forbidden() {
    return Error.forbidden(FORBIDDEN, "You are not allowed to do this.");
  }

  public static Error mfaRequired() {
    return Error.forbidden(MFA_REQUIRED, "Multi-factor authentication is required.");
  }

  public static Error invalidPaging() {
    return Error.validation(VALIDATION_FAILED, "page must be >= 0 and size 1 to 100.");
  }

  /** Paging check: page ≥ 0, size 1..100. */
  public static boolean validPaging(int page, int size) {
    return page >= 0 && size >= 1 && size <= 100;
  }
}
