package org.jobsite.matching.domain.model;

import org.jobsite.buildingblocks.domain.Error;

/** Error catalogue of BC-11 (package 10.3). */
public final class MatchingErrors {

  public static final String INVALID_WEIGHTS = "MATCHING_INVALID_WEIGHTS";
  public static final String INVALID_THRESHOLD = "MATCHING_INVALID_THRESHOLD";
  public static final String INVALID_SHORTLIST_SIZE = "MATCHING_INVALID_SHORTLIST_SIZE";
  public static final String REASON_REQUIRED = "MATCHING_REASON_REQUIRED";
  public static final String INVALID_QUALIFICATION = "MATCHING_INVALID_QUALIFICATION";
  public static final String INACTIVE_SKILL_CODE = "MATCHING_INACTIVE_SKILL_CODE";
  public static final String INVALID_SEARCH_CRITERIA = "MATCHING_INVALID_SEARCH_CRITERIA";
  public static final String AVAILABILITY_NOT_SUPPORTED = "MATCHING_AVAILABILITY_NOT_SUPPORTED";
  public static final String INVALID_SIGNAL = "MATCHING_INVALID_SIGNAL";
  public static final String NOT_EMPLOYER_MEMBER = "MATCHING_NOT_EMPLOYER_MEMBER";
  public static final String NOT_JOB_OWNER = "MATCHING_NOT_JOB_OWNER";
  public static final String JOB_NOT_FOUND = "MATCHING_JOB_NOT_FOUND";
  public static final String CANDIDATE_NOT_FOUND = "MATCHING_CANDIDATE_NOT_FOUND";
  public static final String NOT_ON_SHORTLIST = "MATCHING_NOT_ON_SHORTLIST";
  public static final String NOT_IN_TALENT_POOL = "MATCHING_NOT_IN_TALENT_POOL";
  public static final String POLICY_VERSION_NOT_FOUND = "MATCHING_POLICY_VERSION_NOT_FOUND";
  public static final String RECOMMENDATION_NOT_FOUND = "MATCHING_RECOMMENDATION_NOT_FOUND";
  public static final String ALREADY_ON_SHORTLIST = "MATCHING_ALREADY_ON_SHORTLIST";
  public static final String ALREADY_IN_TALENT_POOL = "MATCHING_ALREADY_IN_TALENT_POOL";
  public static final String ROLLBACK_TARGET_ACTIVE = "MATCHING_ROLLBACK_TARGET_ACTIVE";
  public static final String JOB_HAS_NO_EMPLOYER = "MATCHING_JOB_HAS_NO_EMPLOYER";
  public static final String RECOMMENDATION_INVALID_TRANSITION =
      "MATCHING_RECOMMENDATION_INVALID_TRANSITION";
  public static final String UPSTREAM_UNAVAILABLE = "MATCHING_UPSTREAM_UNAVAILABLE";

  private MatchingErrors() {}

  public static Error invalidWeights(String detail) {
    return Error.validation(INVALID_WEIGHTS, "Invalid matching weights: " + detail);
  }

  public static Error invalidThreshold() {
    return Error.validation(INVALID_THRESHOLD, "The threshold must be between 0 and 100.");
  }

  public static Error invalidShortlistSize() {
    return Error.validation(
        INVALID_SHORTLIST_SIZE, "The shortlist size must be between 1 and 1000.");
  }

  public static Error reasonRequired() {
    return Error.validation(
        REASON_REQUIRED, "A reason of 1 to 500 characters is required for a policy change.");
  }

  public static Error invalidQualification(String detail) {
    return Error.validation(INVALID_QUALIFICATION, "Invalid qualification requirement: " + detail);
  }

  public static Error inactiveSkillCode() {
    return Error.validation(
        INACTIVE_SKILL_CODE, "A mandatory skill is not an active taxonomy skill.");
  }

  public static Error invalidSearchCriteria(String detail) {
    return Error.validation(INVALID_SEARCH_CRITERIA, "Invalid search criteria: " + detail);
  }

  public static Error availabilityNotSupported() {
    return Error.validation(
        AVAILABILITY_NOT_SUPPORTED, "Searching by availability is not supported.");
  }

  public static Error invalidSignal() {
    return Error.validation(INVALID_SIGNAL, "The behavior signal weight is not valid.");
  }

  public static Error notEmployerMember() {
    return Error.forbidden(NOT_EMPLOYER_MEMBER, "The user does not belong to an employer.");
  }

  public static Error notJobOwner() {
    return Error.forbidden(NOT_JOB_OWNER, "The job belongs to another employer.");
  }

  public static Error jobNotFound() {
    return Error.notFound(JOB_NOT_FOUND, "The job posting was not found.");
  }

  public static Error candidateNotFound() {
    return Error.notFound(CANDIDATE_NOT_FOUND, "The candidate was not found.");
  }

  public static Error notOnShortlist() {
    return Error.notFound(NOT_ON_SHORTLIST, "The candidate is not on the shortlist.");
  }

  public static Error notInTalentPool() {
    return Error.notFound(NOT_IN_TALENT_POOL, "The candidate is not in the talent pool.");
  }

  public static Error policyVersionNotFound() {
    return Error.notFound(POLICY_VERSION_NOT_FOUND, "The policy version does not exist.");
  }

  public static Error alreadyOnShortlist() {
    return Error.conflict(ALREADY_ON_SHORTLIST, "The candidate is already on the shortlist.");
  }

  public static Error alreadyInTalentPool() {
    return Error.conflict(ALREADY_IN_TALENT_POOL, "The candidate is already in the talent pool.");
  }

  public static Error rollbackTargetActive() {
    return Error.conflict(ROLLBACK_TARGET_ACTIVE, "The version to restore is already active.");
  }

  public static Error jobHasNoEmployer() {
    return Error.invalidState(JOB_HAS_NO_EMPLOYER, "The job has no employer (partner job).");
  }

  public static Error invalidTransition() {
    return Error.conflict(
        RECOMMENDATION_INVALID_TRANSITION, "The recommendation cannot move to that state.");
  }

  public static Error upstreamUnavailable() {
    return Error.unavailable(UPSTREAM_UNAVAILABLE, "An upstream module is not available.");
  }
}
