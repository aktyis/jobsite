package org.jobsite.employer.domain.model;

import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;

/** Error catalogue of BC-05, prefix {@code EMPLOYER_} (package §10, plan rule 7). */
public final class EmployerErrors {

  private EmployerErrors() {}

  public static Error invalidEmail() {
    return Error.validation("EMPLOYER_INVALID_EMAIL", "The email address is not valid.");
  }

  public static Error invalidMobile() {
    return Error.validation("EMPLOYER_INVALID_MOBILE", "The mobile number must be E.164.");
  }

  public static Error invalidCompanyId() {
    return Error.validation("EMPLOYER_INVALID_COMPANY_ID", "The company ID is not valid.");
  }

  public static Error invalidRegistrationNumber() {
    return Error.validation(
        "EMPLOYER_INVALID_REGISTRATION_NUMBER", "The registration number is not valid.");
  }

  public static Error invalidVatNumber() {
    return Error.validation("EMPLOYER_INVALID_VAT_NUMBER", "The VAT number is not valid.");
  }

  public static Error companyIdTaken() {
    return Error.conflict("EMPLOYER_COMPANY_ID_TAKEN", "The company ID is already registered.");
  }

  public static Error registrationNumberTaken() {
    return Error.conflict(
        "EMPLOYER_REGISTRATION_NUMBER_TAKEN", "The registration number is already registered.");
  }

  public static Error emailTaken() {
    return Error.conflict("EMPLOYER_EMAIL_TAKEN", "The email address is already in use.");
  }

  public static Error mobileTaken() {
    return Error.conflict("EMPLOYER_MOBILE_TAKEN", "The mobile number is already in use.");
  }

  public static Error passwordPolicy() {
    return Error.validation("EMPLOYER_PASSWORD_POLICY", "The password does not meet the policy.");
  }

  public static Error identityUnavailable() {
    return Error.unavailable(
        "EMPLOYER_IDENTITY_UNAVAILABLE", "The identity service is not available.");
  }

  public static Error notFound() {
    return Error.notFound("EMPLOYER_NOT_FOUND", "The employer does not exist.");
  }

  public static Error invalidUrl() {
    return Error.validation("EMPLOYER_INVALID_URL", "The website must be an absolute http(s) URL.");
  }

  public static Error unknownIndustry() {
    return Error.validation("EMPLOYER_UNKNOWN_INDUSTRY", "The industry code is unknown.");
  }

  public static Error unknownCompanySize() {
    return Error.validation("EMPLOYER_UNKNOWN_COMPANY_SIZE", "The company size code is unknown.");
  }

  public static Error notOwner() {
    return Error.forbidden("EMPLOYER_NOT_OWNER", "Only an owner of the employer may do this.");
  }

  public static Error forbidden() {
    return Error.forbidden("EMPLOYER_FORBIDDEN", "Access to the company documents is denied.");
  }

  /** The activated account's employer is not visible yet; the inbox retries (UNAVAILABLE). */
  public static Error ownerNotFoundYet() {
    return new Error(
        "EMPLOYER_OWNER_NOT_FOUND_YET",
        "No employer for the activated account yet.",
        ErrorKind.UNAVAILABLE);
  }

  public static Error fieldInvalid(String field) {
    return Error.validation("EMPLOYER_FIELD_INVALID", "The field '" + field + "' is not valid.");
  }

  public static Error invalidTransition() {
    return Error.invalidState(
        "EMPLOYER_INVALID_TRANSITION", "The employer is not in a state that allows this.");
  }

  public static Error reasonRequired() {
    return Error.validation("EMPLOYER_REASON_REQUIRED", "A reason is required.");
  }

  public static Error notActive() {
    return Error.invalidState("EMPLOYER_NOT_ACTIVE", "The employer is not active.");
  }

  public static Error alreadyVerified() {
    return Error.invalidState("EMPLOYER_ALREADY_VERIFIED", "The employer is already verified.");
  }

  public static Error verificationOpenExists() {
    return Error.conflict(
        "EMPLOYER_VERIFICATION_OPEN_EXISTS", "A verification request is already open.");
  }

  public static Error verificationInvalidTransition() {
    return Error.invalidState(
        "EMPLOYER_VERIFICATION_INVALID_TRANSITION",
        "The verification request is not in a state that allows this.");
  }

  public static Error verificationNotFound() {
    return Error.notFound(
        "EMPLOYER_VERIFICATION_NOT_FOUND", "There is no open verification request.");
  }

  public static Error verificationReasonRequired() {
    return Error.validation("EMPLOYER_VERIFICATION_REASON_REQUIRED", "A rejection needs a reason.");
  }

  public static Error unsupportedFileType() {
    return Error.validation("EMPLOYER_UNSUPPORTED_FILE_TYPE", "The file type is not allowed.");
  }

  public static Error fileTooLarge() {
    return Error.validation("EMPLOYER_FILE_TOO_LARGE", "The file is too large.");
  }

  public static Error documentStoreUnavailable() {
    return Error.unavailable(
        "EMPLOYER_DOCUMENT_STORE_UNAVAILABLE", "The document store is not available.");
  }

  public static Error imageLimit() {
    return Error.conflict("EMPLOYER_IMAGE_LIMIT", "An employer can have at most 10 images.");
  }

  public static Error documentNotFound() {
    return Error.notFound("EMPLOYER_DOCUMENT_NOT_FOUND", "The document does not exist.");
  }

  public static Error userAlreadyMember() {
    return Error.conflict(
        "EMPLOYER_USER_ALREADY_MEMBER", "The user already belongs to an employer.");
  }

  public static Error userAccountNotFound() {
    return Error.notFound("EMPLOYER_USER_ACCOUNT_NOT_FOUND", "The user account does not exist.");
  }

  public static Error memberNotEligible() {
    return Error.validation(
        "EMPLOYER_MEMBER_NOT_ELIGIBLE", "The user account cannot become an employer member.");
  }

  public static Error lastOwner() {
    return Error.invalidState("EMPLOYER_LAST_OWNER", "The last owner cannot be removed.");
  }

  /** {@code NOT_MEMBER} is 404 on /me and member removal, 403 on the verification status. */
  public static Error notMember(boolean asForbidden) {
    String message = "The user is not a member of the employer.";
    return asForbidden
        ? Error.forbidden("EMPLOYER_NOT_MEMBER", message)
        : Error.notFound("EMPLOYER_NOT_MEMBER", message);
  }
}
