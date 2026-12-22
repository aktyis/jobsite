package org.jobsite.jobposting.domain.model;

import java.util.List;
import org.jobsite.buildingblocks.domain.Error;

/**
 * Error catalogue of BC-07 (package §10; kinds per plan rule 7). Messages name fields and rules,
 * never input values: the kernel copies {@code "CODE: message"} into {@code inbox.last_error}.
 */
public final class JobPostingErrors {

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

  /**
   * Separator between a field name and its rule in a message ({@code "title: must not be blank"}).
   */
  public static final String FIELD_SEPARATOR = ": ";

  private JobPostingErrors() {}

  public static Error notEmployerMember() {
    return Error.forbidden(NOT_EMPLOYER_MEMBER, "The user is not a member of an employer.");
  }

  public static Error notOwner() {
    return Error.forbidden(NOT_OWNER, "The job posting belongs to another employer or a partner.");
  }

  public static Error notFound() {
    return Error.notFound(NOT_FOUND, "The job posting does not exist.");
  }

  public static Error validation(String field, String rule) {
    return Error.validation(VALIDATION_FAILED, field + FIELD_SEPARATOR + rule);
  }

  public static Error locationRequired() {
    return Error.validation(
        LOCATION_REQUIRED,
        "location" + FIELD_SEPARATOR + "a physical or hybrid job needs a governorate.");
  }

  public static Error genderJustificationRequired() {
    return Error.validation(
        GENDER_JUSTIFICATION_REQUIRED,
        "genderJustification"
            + FIELD_SEPARATOR
            + "a gender requirement needs a legal justification.");
  }

  public static Error invalidReferenceCode(String field) {
    return Error.validation(
        INVALID_REFERENCE_CODE, field + FIELD_SEPARATOR + "is not an active reference code.");
  }

  public static Error suspendedLocked() {
    return Error.invalidState(
        SUSPENDED_LOCKED, "The posting is suspended; only an admin can change it.");
  }

  public static Error invalidTransition(JobPostingStatus from, String action) {
    return Error.invalidState(
        INVALID_TRANSITION, "Cannot " + action + " a posting in status " + from + ".");
  }

  public static Error noncompliant(List<String> fields) {
    return Error.validation(
        SCHEMA_ORG_NONCOMPLIANT,
        "The posting is not Schema.org compliant" + FIELD_SEPARATOR + String.join(",", fields));
  }

  /**
   * The violations as {@code field=rule} tokens after the last separator (read by the REST layer).
   */
  public static Error noncompliant(org.jobsite.jobposting.domain.policy.ComplianceResult result) {
    return noncompliant(
        result.violations().stream().map(v -> v.field() + "=" + v.rule()).distinct().toList());
  }

  public static Error concurrentModification() {
    return Error.conflict(
        CONCURRENT_MODIFICATION, "The posting was changed by someone else; reload and retry.");
  }

  public static Error deadlineNotInFuture() {
    return Error.validation(
        DEADLINE_NOT_IN_FUTURE, "deadline" + FIELD_SEPARATOR + "must be after today.");
  }

  public static Error inactiveTaxonomyCode() {
    return Error.validation(
        INACTIVE_TAXONOMY_CODE, "The posting uses a retired or unknown taxonomy code.");
  }

  public static Error deadlineNotLater() {
    return Error.validation(
        DEADLINE_NOT_LATER,
        "deadline" + FIELD_SEPARATOR + "must be later than the current deadline.");
  }

  public static Error deadlineNotPassed() {
    return Error.invalidState(
        DEADLINE_NOT_PASSED, "The deadline has not passed or autoClose is off.");
  }

  public static Error reasonRequired() {
    return Error.validation(REASON_REQUIRED, "A reason is required.");
  }

  public static Error partnerPostingArchived() {
    return Error.invalidState(
        PARTNER_POSTING_ARCHIVED, "The partner posting is archived and cannot be re-imported.");
  }

  public static Error unsupportedGrouping() {
    return Error.validation(UNSUPPORTED_GROUPING, "The grouping is not supported.");
  }
}
