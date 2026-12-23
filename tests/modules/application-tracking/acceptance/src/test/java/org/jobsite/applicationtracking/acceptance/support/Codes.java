package org.jobsite.applicationtracking.acceptance.support;

/** Error codes of package §10 as the tests assert them (no production constant is referenced). */
public final class Codes {

  public static final String NOT_FOUND = "APPLICATION_TRACKING_NOT_FOUND";
  public static final String JOB_NOT_FOUND = "APPLICATION_TRACKING_JOB_NOT_FOUND";
  public static final String JOB_NOT_OPEN = "APPLICATION_TRACKING_JOB_NOT_OPEN";
  public static final String ALREADY_APPLIED = "APPLICATION_TRACKING_ALREADY_APPLIED";
  public static final String PROFILE_NOT_FOUND = "APPLICATION_TRACKING_PROFILE_NOT_FOUND";
  public static final String SEEKER_NOT_ACTIVE = "APPLICATION_TRACKING_SEEKER_NOT_ACTIVE";
  public static final String UPSTREAM_UNAVAILABLE = "APPLICATION_TRACKING_UPSTREAM_UNAVAILABLE";
  public static final String INVALID_TRANSITION = "APPLICATION_TRACKING_INVALID_TRANSITION";
  public static final String INVALID_TARGET_STATUS = "APPLICATION_TRACKING_INVALID_TARGET_STATUS";
  public static final String NOT_EMPLOYER_MEMBER = "APPLICATION_TRACKING_NOT_EMPLOYER_MEMBER";

  private Codes() {}
}
