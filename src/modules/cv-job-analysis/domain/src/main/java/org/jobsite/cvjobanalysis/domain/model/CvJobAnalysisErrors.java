package org.jobsite.cvjobanalysis.domain.model;

import org.jobsite.buildingblocks.domain.Error;

/** Error catalogue of BC-09 (package §10; prefix {@code CV_JOB_ANALYSIS_}). */
public final class CvJobAnalysisErrors {

  public static final String INVALID_TRANSITION = "CV_JOB_ANALYSIS_INVALID_TRANSITION";
  public static final String FIELDS_LOCKED = "CV_JOB_ANALYSIS_FIELDS_LOCKED";
  public static final String INVALID_FIELD = "CV_JOB_ANALYSIS_INVALID_FIELD";
  public static final String FAILURE_REASON_REQUIRED = "CV_JOB_ANALYSIS_FAILURE_REASON_REQUIRED";
  public static final String INVALID_CONFIDENCE = "CV_JOB_ANALYSIS_INVALID_CONFIDENCE";
  public static final String INVALID_THRESHOLD = "CV_JOB_ANALYSIS_INVALID_THRESHOLD";
  public static final String IMPORTANCE_NOT_ALLOWED = "CV_JOB_ANALYSIS_IMPORTANCE_NOT_ALLOWED";
  public static final String DUPLICATE_SKILL = "CV_JOB_ANALYSIS_DUPLICATE_SKILL";
  public static final String PARSED_RESUME_NOT_FOUND = "CV_JOB_ANALYSIS_PARSED_RESUME_NOT_FOUND";
  public static final String FIELD_NOT_FOUND = "CV_JOB_ANALYSIS_FIELD_NOT_FOUND";
  public static final String SEEKER_NOT_FOUND = "CV_JOB_ANALYSIS_SEEKER_NOT_FOUND";
  public static final String JOB_POSTING_NOT_FOUND = "CV_JOB_ANALYSIS_JOB_POSTING_NOT_FOUND";
  public static final String PROFILE_NOT_FOUND = "CV_JOB_ANALYSIS_PROFILE_NOT_FOUND";
  public static final String QUERY_INVALID = "CV_JOB_ANALYSIS_QUERY_INVALID";
  public static final String UPSTREAM_UNAVAILABLE = "CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE";
  public static final String PARSER_ERROR = "CV_JOB_ANALYSIS_PARSER_ERROR";

  private CvJobAnalysisErrors() {}

  public static Error invalidTransition(String detail) {
    return Error.invalidState(INVALID_TRANSITION, "Transition not allowed: " + detail + ".");
  }

  public static Error fieldsLocked() {
    return Error.invalidState(FIELDS_LOCKED, "Fields can only be added while extracting.");
  }

  public static Error invalidField(String detail) {
    return Error.validation(INVALID_FIELD, "Invalid field: " + detail + ".");
  }

  public static Error failureReasonRequired() {
    return Error.validation(FAILURE_REASON_REQUIRED, "A failed parse needs a failure reason.");
  }

  public static Error invalidConfidence() {
    return Error.validation(INVALID_CONFIDENCE, "A confidence score is an integer from 0 to 100.");
  }

  /** The message never carries the offending value (it may be free text). */
  public static Error invalidThreshold() {
    return Error.validation(
        INVALID_THRESHOLD, "The low-confidence threshold is an integer from 0 to 100.");
  }

  public static Error importanceNotAllowed(String detail) {
    return Error.validation(IMPORTANCE_NOT_ALLOWED, "Importance not allowed: " + detail + ".");
  }

  public static Error duplicateSkill() {
    return Error.validation(DUPLICATE_SKILL, "A profile holds at most one entry per skill code.");
  }

  public static Error parsedResumeNotFound() {
    return Error.notFound(PARSED_RESUME_NOT_FOUND, "No parsed resume for this resume.");
  }

  public static Error fieldNotFound() {
    return Error.notFound(FIELD_NOT_FOUND, "No such extracted field.");
  }

  public static Error seekerNotFound() {
    return Error.notFound(SEEKER_NOT_FOUND, "The job seeker is not known.");
  }

  public static Error jobPostingNotFound() {
    return Error.notFound(JOB_POSTING_NOT_FOUND, "The job posting is not known.");
  }

  public static Error profileNotFound() {
    return Error.notFound(PROFILE_NOT_FOUND, "No matching profile.");
  }

  public static Error queryInvalid() {
    return Error.validation(QUERY_INVALID, "A query is 1 to 200 characters long.");
  }

  public static Error upstreamUnavailable() {
    return Error.unavailable(UPSTREAM_UNAVAILABLE, "A dependency is temporarily unavailable.");
  }

  public static Error parserError() {
    return Error.invalidState(PARSER_ERROR, "The document could not be analysed.");
  }
}
