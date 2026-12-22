package org.jobsite.partnerintegration.domain.model;

import java.util.List;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.domain.Error;

/**
 * Error catalogue of BC-08 (package §10, slice plan rule 6). Messages never contain raw values of a
 * partner file or contact data.
 */
public final class PartnerIntegrationErrors {

  public static final String VALIDATION_FAILED = "PARTNER_INTEGRATION_VALIDATION_FAILED";
  public static final String DUPLICATE_WEBSITE = "PARTNER_INTEGRATION_DUPLICATE_WEBSITE";
  public static final String USER_ALREADY_PARTNER = "PARTNER_INTEGRATION_USER_ALREADY_PARTNER";
  public static final String NOT_FOUND = "PARTNER_INTEGRATION_NOT_FOUND";
  public static final String NOT_MOL_RECOMMENDED = "PARTNER_INTEGRATION_NOT_MOL_RECOMMENDED";
  public static final String INVALID_TRANSITION = "PARTNER_INTEGRATION_INVALID_TRANSITION";
  public static final String REASON_REQUIRED = "PARTNER_INTEGRATION_REASON_REQUIRED";
  public static final String NOT_PARTNER_USER = "PARTNER_INTEGRATION_NOT_PARTNER_USER";
  public static final String DUPLICATE_STANDARD_FIELD =
      "PARTNER_INTEGRATION_DUPLICATE_STANDARD_FIELD";
  public static final String MAPPING_NOT_FOUND = "PARTNER_INTEGRATION_MAPPING_NOT_FOUND";
  public static final String REQUIRED_FIELDS_UNMAPPED =
      "PARTNER_INTEGRATION_REQUIRED_FIELDS_UNMAPPED";
  public static final String PARTNER_NOT_APPROVED = "PARTNER_INTEGRATION_PARTNER_NOT_APPROVED";
  public static final String NO_ACTIVE_MAPPING = "PARTNER_INTEGRATION_NO_ACTIVE_MAPPING";
  public static final String FILE_UNREADABLE = "PARTNER_INTEGRATION_FILE_UNREADABLE";
  public static final String FILE_TOO_LARGE = "PARTNER_INTEGRATION_FILE_TOO_LARGE";
  public static final String IMPORT_RUN_NOT_FOUND = "PARTNER_INTEGRATION_IMPORT_RUN_NOT_FOUND";

  /** Row-only codes: stored in {@code import_row_error}, never an HTTP status (Q-BC08-P10). */
  public static final String TRANSFORM_FAILED = "PARTNER_INTEGRATION_TRANSFORM_FAILED";

  public static final String SCHEMA_ORG_NONCOMPLIANT =
      "PARTNER_INTEGRATION_SCHEMA_ORG_NONCOMPLIANT";
  public static final String BACKLINK_MISSING = "PARTNER_INTEGRATION_BACKLINK_MISSING";
  public static final String IDENTIFIER_MISSING = "PARTNER_INTEGRATION_IDENTIFIER_MISSING";
  public static final String ROW_FAILED = "PARTNER_INTEGRATION_ROW_FAILED";

  /** Kernel code for {@code ignoreUnchangedHash = true} by a non-ADMIN (Q-SAGA-06). */
  public static final String COMMON_FORBIDDEN = "COMMON_FORBIDDEN";

  private PartnerIntegrationErrors() {}

  public static Error validationFailed(String field, String reason) {
    return Error.validation(VALIDATION_FAILED, field + ": " + reason);
  }

  public static Error duplicateWebsite() {
    return Error.conflict(DUPLICATE_WEBSITE, "A partner with this website is already registered.");
  }

  public static Error userAlreadyPartner() {
    return Error.conflict(USER_ALREADY_PARTNER, "This user is already the contact of a partner.");
  }

  public static Error notFound() {
    return Error.notFound(NOT_FOUND, "Partner not found.");
  }

  public static Error notMolRecommended() {
    return Error.invalidState(
        NOT_MOL_RECOMMENDED, "The partner is not recommended by the Ministry of Labour.");
  }

  public static Error invalidTransition(String detail) {
    return Error.invalidState(INVALID_TRANSITION, detail);
  }

  public static Error reasonRequired() {
    return Error.validation(REASON_REQUIRED, "A reason is required.");
  }

  public static Error notPartnerUser() {
    return Error.forbidden(NOT_PARTNER_USER, "This user does not manage this partner.");
  }

  public static Error duplicateStandardField(StandardField field) {
    return Error.validation(
        DUPLICATE_STANDARD_FIELD, "Standard field " + field + " is mapped more than once.");
  }

  public static Error mappingNotFound(int version) {
    return Error.notFound(MAPPING_NOT_FOUND, "Data mapping version " + version + " not found.");
  }

  public static Error requiredFieldsUnmapped(List<StandardField> missing) {
    String names = missing.stream().map(StandardField::name).collect(Collectors.joining(", "));
    return Error.validation(
        REQUIRED_FIELDS_UNMAPPED, "Required standard fields are not mapped: " + names);
  }

  public static Error partnerNotApproved() {
    return Error.invalidState(PARTNER_NOT_APPROVED, "The partner is not approved for imports.");
  }

  public static Error noActiveMapping() {
    return Error.invalidState(NO_ACTIVE_MAPPING, "The partner has no active data mapping.");
  }

  public static Error fileUnreadable(String detail) {
    return Error.validation(FILE_UNREADABLE, "The file cannot be read: " + detail);
  }

  public static Error fileTooLarge(String detail) {
    return Error.validation(FILE_TOO_LARGE, "The file is too large: " + detail);
  }

  public static Error importRunNotFound() {
    return Error.notFound(IMPORT_RUN_NOT_FOUND, "Import run not found.");
  }

  public static Error commonForbidden() {
    return Error.forbidden(
        COMMON_FORBIDDEN, "Only an administrator may ignore the unchanged hash.");
  }
}
