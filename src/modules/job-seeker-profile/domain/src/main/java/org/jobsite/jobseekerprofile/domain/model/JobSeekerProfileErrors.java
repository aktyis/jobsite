package org.jobsite.jobseekerprofile.domain.model;

import org.jobsite.buildingblocks.domain.Error;

/** Error catalogue of BC-04 (package §10; kinds per Q-BC04-PL-01). */
public final class JobSeekerProfileErrors {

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

  private JobSeekerProfileErrors() {}

  public static Error invalidName() {
    return Error.validation(INVALID_NAME, "First and last name are required (max 100 chars).");
  }

  public static Error invalidEmail() {
    return Error.validation(INVALID_EMAIL, "The email address is not valid.");
  }

  public static Error invalidMobile() {
    return Error.validation(INVALID_MOBILE, "The mobile number is not valid.");
  }

  public static Error emailTaken() {
    return Error.conflict(EMAIL_TAKEN, "The email address is already registered.");
  }

  public static Error mobileTaken() {
    return Error.conflict(MOBILE_TAKEN, "The mobile number is already registered.");
  }

  public static Error passwordPolicy() {
    return Error.validation(PASSWORD_POLICY, "The password does not meet the policy.");
  }

  public static Error identityUnavailable() {
    return Error.unavailable(IDENTITY_UNAVAILABLE, "Identity service unavailable.");
  }

  public static Error notFound() {
    return Error.notFound(NOT_FOUND, "Job seeker not found.");
  }

  /** The seeker is not there yet; the inbox retries (Q-BC04-PL-05). */
  public static Error notFoundRetry() {
    return Error.unavailable(NOT_FOUND, "Job seeker not found yet.");
  }

  public static Error invalidTransition() {
    return Error.invalidState(INVALID_TRANSITION, "Not allowed in the current account state.");
  }

  public static Error notActivated() {
    return Error.invalidState(NOT_ACTIVATED, "The account is not activated yet.");
  }

  public static Error levelOrder() {
    return Error.invalidState(LEVEL_ORDER, "Onboarding levels must be completed in order.");
  }

  public static Error level2Incomplete() {
    return Error.validation(
        LEVEL2_INCOMPLETE, "Level 2 needs education, a skill and a current address.");
  }

  public static Error invalidUrl() {
    return Error.validation(INVALID_URL, "A link must be an absolute http or https URL.");
  }

  public static Error unknownSkill() {
    return Error.validation(UNKNOWN_SKILL, "The skill is not in the taxonomy.");
  }

  public static Error retiredSkill() {
    return Error.validation(RETIRED_SKILL, "The skill is retired.");
  }

  public static Error unknownOccupation() {
    return Error.validation(UNKNOWN_OCCUPATION, "The occupation is not in the taxonomy.");
  }

  public static Error unknownTrainingProgram() {
    return Error.validation(UNKNOWN_TRAINING_PROGRAM, "The training program is unknown.");
  }

  public static Error invalidDateRange() {
    return Error.validation(INVALID_DATE_RANGE, "The end must not be before the start.");
  }

  public static Error invalidSalary() {
    return Error.validation(INVALID_SALARY, "The salary is not valid.");
  }

  public static Error fieldInvalid() {
    return Error.validation(FIELD_INVALID, "A field is missing or invalid.");
  }

  public static Error unsupportedFileType() {
    return Error.validation(UNSUPPORTED_FILE_TYPE, "The file type is not allowed.");
  }

  public static Error fileTooLarge() {
    return Error.validation(FILE_TOO_LARGE, "The file is too large.");
  }

  public static Error documentStoreUnavailable() {
    return Error.unavailable(DOCUMENT_STORE_UNAVAILABLE, "The document store is unavailable.");
  }

  public static Error suggestionNotFound() {
    return Error.notFound(SUGGESTION_NOT_FOUND, "The suggestion was not found.");
  }

  public static Error publicLinkRequiresPublic() {
    return Error.invalidState(
        PUBLIC_LINK_REQUIRES_PUBLIC, "A public link needs a PUBLIC profile.");
  }

  public static Error publicLinkNotFound() {
    return Error.notFound(PUBLIC_LINK_NOT_FOUND, "The public profile was not found.");
  }

  public static Error profileNotVisible() {
    return Error.notFound(PROFILE_NOT_VISIBLE, "The profile is not visible.");
  }

  public static Error documentNotFound() {
    return Error.notFound(DOCUMENT_NOT_FOUND, "The document was not found.");
  }

  public static Error notVisible() {
    return Error.forbidden(NOT_VISIBLE, "The document is not visible to you.");
  }

  public static Error notConfirmed() {
    return Error.validation(NOT_CONFIRMED, "The action must be confirmed.");
  }

  public static Error reasonRequired() {
    return Error.validation(REASON_REQUIRED, "A reason is required.");
  }

  public static Error adminDeactivated() {
    return Error.invalidState(
        ADMIN_DEACTIVATED, "An administrator deactivated the account; contact support.");
  }

  /** Status query: no process (404). */
  public static Error deletionNotFound() {
    return Error.notFound(DELETION_NOT_FOUND, "No account deletion exists.");
  }

  /** Ack before the process row exists: retried by the inbox (Saga F-1). */
  public static Error deletionNotFoundRetry() {
    return Error.unavailable(DELETION_NOT_FOUND, "The account deletion has not started yet.");
  }
}
