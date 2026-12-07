package org.jobsite.taxonomy.domain.model;

import org.jobsite.buildingblocks.domain.Error;

/** The module's error codes (BC-02 §10, §12; prefix {@code TAXONOMY_}). */
public final class TaxonomyErrors {

  public static final String INVALID_CODE = "TAXONOMY_INVALID_CODE";
  public static final String LABEL_REQUIRED = "TAXONOMY_LABEL_REQUIRED";
  public static final String CODE_ALREADY_EXISTS = "TAXONOMY_CODE_ALREADY_EXISTS";
  public static final String SYNONYM_CONFLICT = "TAXONOMY_SYNONYM_CONFLICT";
  public static final String CHANGE_CONFLICT = "TAXONOMY_CHANGE_CONFLICT";
  public static final String PARENT_NOT_FOUND = "TAXONOMY_PARENT_NOT_FOUND";
  public static final String HIERARCHY_CYCLE = "TAXONOMY_HIERARCHY_CYCLE";
  public static final String ORDER_INVALID = "TAXONOMY_ORDER_INVALID";
  public static final String ATTRIBUTE_INVALID = "TAXONOMY_ATTRIBUTE_INVALID";
  public static final String ITEM_NOT_FOUND = "TAXONOMY_ITEM_NOT_FOUND";
  public static final String ITEM_ALREADY_RETIRED = "TAXONOMY_ITEM_ALREADY_RETIRED";
  public static final String REPLACEMENT_INVALID = "TAXONOMY_REPLACEMENT_INVALID";
  public static final String PROPOSAL_NOT_FOUND = "TAXONOMY_PROPOSAL_NOT_FOUND";
  public static final String CHANGE_SET_EMPTY = "TAXONOMY_CHANGE_SET_EMPTY";
  public static final String CONCURRENT_PUBLISH = "TAXONOMY_CONCURRENT_PUBLISH";
  public static final String FORBIDDEN = "TAXONOMY_FORBIDDEN";
  public static final String CSV_INVALID = "TAXONOMY_CSV_INVALID";
  public static final String CSV_TOO_LARGE = "TAXONOMY_CSV_TOO_LARGE";
  public static final String INVALID_QUERY = "TAXONOMY_INVALID_QUERY";
  public static final String RELEASE_NOT_FOUND = "TAXONOMY_RELEASE_NOT_FOUND";
  public static final String REFERENCE_LIST_NOT_FOUND = "TAXONOMY_REFERENCE_LIST_NOT_FOUND";

  /**
   * Reserved kernel code (Foundations §9) reused for an invalid {@code externalRef}: the package
   * defines no module code for it (code review S3).
   */
  public static final String VALIDATION_FAILED = "COMMON_VALIDATION_FAILED";

  private TaxonomyErrors() {}

  public static Error invalidCode() {
    return Error.validation(INVALID_CODE, "The code is not a valid taxonomy code.");
  }

  public static Error labelRequired() {
    return Error.validation(
        LABEL_REQUIRED, "Arabic and English labels are required (1 to 200 characters).");
  }

  public static Error codeAlreadyExists() {
    return Error.conflict(CODE_ALREADY_EXISTS, "An item with this code already exists.");
  }

  public static Error synonymConflict() {
    return Error.conflict(SYNONYM_CONFLICT, "The synonym already belongs to another active skill.");
  }

  public static Error changeConflict() {
    return Error.conflict(
        CHANGE_CONFLICT, "The draft change set already holds a proposal for this item.");
  }

  /** A concurrent writer changed the draft first (lost race on save); the client may retry. */
  public static Error concurrentChange() {
    return Error.conflict(
        CHANGE_CONFLICT, "The draft change set was changed at the same time. Please retry.");
  }

  public static Error externalRefInvalid() {
    return Error.validation(
        VALIDATION_FAILED,
        "The external reference must be an absolute http(s) URI of at most "
            + TextRules.MAX_EXTERNAL_REF_LENGTH
            + " characters.");
  }

  public static Error parentNotFound() {
    return Error.validation(PARENT_NOT_FOUND, "The parent occupation does not exist.");
  }

  public static Error hierarchyCycle() {
    return Error.validation(HIERARCHY_CYCLE, "The parent would create a cycle in the hierarchy.");
  }

  public static Error orderInvalid() {
    return Error.validation(ORDER_INVALID, "The order is invalid or already taken in this list.");
  }

  public static Error attributeInvalid() {
    return Error.validation(ATTRIBUTE_INVALID, "The attributes are not valid for this list.");
  }

  public static Error itemNotFound() {
    return Error.notFound(ITEM_NOT_FOUND, "The taxonomy item was not found.");
  }

  public static Error itemAlreadyRetired() {
    return Error.invalidState(ITEM_ALREADY_RETIRED, "The taxonomy item is already retired.");
  }

  public static Error replacementInvalid() {
    return Error.validation(
        REPLACEMENT_INVALID, "The replacement must be another active item of the same type.");
  }

  public static Error proposalNotFound() {
    return Error.notFound(PROPOSAL_NOT_FOUND, "The proposal was not found in the draft.");
  }

  public static Error changeSetEmpty() {
    return Error.invalidState(CHANGE_SET_EMPTY, "There are no proposed changes to publish.");
  }

  public static Error concurrentPublish() {
    return Error.conflict(CONCURRENT_PUBLISH, "Another release was published at the same time.");
  }

  public static Error forbidden() {
    return Error.forbidden(FORBIDDEN, "Only administrators may curate the taxonomy.");
  }

  public static Error csvInvalid(int rowErrors) {
    return Error.validation(CSV_INVALID, "The CSV file has " + rowErrors + " invalid row(s).");
  }

  public static Error csvTooLarge() {
    return Error.validation(
        CSV_TOO_LARGE, "The CSV file exceeds the limit of 10,000 rows or 5 MB.");
  }

  public static Error invalidQuery() {
    return Error.validation(INVALID_QUERY, "The search text must have 1 to 100 characters.");
  }

  public static Error releaseNotFound() {
    return Error.notFound(RELEASE_NOT_FOUND, "The taxonomy release was not found.");
  }

  public static Error referenceListNotFound() {
    return Error.notFound(REFERENCE_LIST_NOT_FOUND, "The reference list was not found.");
  }
}
