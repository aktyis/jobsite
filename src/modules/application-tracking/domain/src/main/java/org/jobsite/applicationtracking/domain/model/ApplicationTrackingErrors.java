package org.jobsite.applicationtracking.domain.model;

import org.jobsite.buildingblocks.domain.Error;

/** Error catalogue of BC-13 (package section 10); kinds decide the HTTP status. */
public final class ApplicationTrackingErrors {

  public static final String NOT_FOUND = "APPLICATION_TRACKING_NOT_FOUND";
  public static final String JOB_NOT_FOUND = "APPLICATION_TRACKING_JOB_NOT_FOUND";
  public static final String JOB_NOT_OPEN = "APPLICATION_TRACKING_JOB_NOT_OPEN";
  public static final String ALREADY_APPLIED = "APPLICATION_TRACKING_ALREADY_APPLIED";
  public static final String PROFILE_NOT_FOUND = "APPLICATION_TRACKING_PROFILE_NOT_FOUND";
  public static final String SEEKER_NOT_ACTIVE = "APPLICATION_TRACKING_SEEKER_NOT_ACTIVE";
  public static final String UPSTREAM_UNAVAILABLE = "APPLICATION_TRACKING_UPSTREAM_UNAVAILABLE";
  public static final String NOT_EMPLOYER_MEMBER = "APPLICATION_TRACKING_NOT_EMPLOYER_MEMBER";
  public static final String INVALID_TRANSITION = "APPLICATION_TRACKING_INVALID_TRANSITION";
  public static final String INVALID_TARGET_STATUS = "APPLICATION_TRACKING_INVALID_TARGET_STATUS";

  private ApplicationTrackingErrors() {}

  public static Error notFound() {
    return Error.notFound(NOT_FOUND, "The application was not found.");
  }

  public static Error jobNotFound() {
    return Error.notFound(JOB_NOT_FOUND, "The job posting was not found.");
  }

  public static Error jobNotOpen() {
    return Error.invalidState(JOB_NOT_OPEN, "The job does not take applications.");
  }

  public static Error alreadyApplied() {
    return Error.conflict(ALREADY_APPLIED, "You have already applied to this job.");
  }

  public static Error profileNotFound() {
    return Error.invalidState(PROFILE_NOT_FOUND, "There is no confirmed profile to apply with.");
  }

  public static Error seekerNotActive() {
    return Error.invalidState(SEEKER_NOT_ACTIVE, "The job seeker account is not active.");
  }

  public static Error upstreamUnavailable() {
    return Error.unavailable(UPSTREAM_UNAVAILABLE, "A required module is unavailable.");
  }

  public static Error notEmployerMember() {
    return Error.forbidden(NOT_EMPLOYER_MEMBER, "The user is not a member of an employer.");
  }

  public static Error invalidTransition() {
    return Error.invalidState(INVALID_TRANSITION, "The status change is not allowed.");
  }

  public static Error invalidTargetStatus() {
    return Error.validation(INVALID_TARGET_STATUS, "The target status is not allowed.");
  }
}
