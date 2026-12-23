package org.jobsite.jobdiscovery.domain.model;

import org.jobsite.buildingblocks.domain.Error;

/** Error catalogue of BC-12 (package 10; kinds: Q-BC12-P01). */
public final class JobDiscoveryErrors {

  public static final String INVALID_CRITERIA = "JOB_DISCOVERY_INVALID_CRITERIA";
  public static final String EMPTY_CRITERIA = "JOB_DISCOVERY_EMPTY_CRITERIA";
  public static final String UNKNOWN_TAXONOMY_CODE = "JOB_DISCOVERY_UNKNOWN_TAXONOMY_CODE";
  public static final String INVALID_NAME = "JOB_DISCOVERY_INVALID_NAME";
  public static final String NOT_OWNER = "JOB_DISCOVERY_NOT_OWNER";
  public static final String JOB_NOT_FOUND = "JOB_DISCOVERY_JOB_NOT_FOUND";
  public static final String SAVED_SEARCH_NOT_FOUND = "JOB_DISCOVERY_SAVED_SEARCH_NOT_FOUND";
  public static final String NOT_FOUND = "JOB_DISCOVERY_NOT_FOUND";
  public static final String JOB_NOT_AVAILABLE = "JOB_DISCOVERY_JOB_NOT_AVAILABLE";
  public static final String NAME_TAKEN = "JOB_DISCOVERY_SAVED_SEARCH_NAME_TAKEN";
  public static final String CONCURRENT_MODIFICATION = "JOB_DISCOVERY_CONCURRENT_MODIFICATION";
  public static final String SEARCH_UNAVAILABLE = "JOB_DISCOVERY_SEARCH_UNAVAILABLE";
  public static final String TAXONOMY_UNAVAILABLE = "JOB_DISCOVERY_TAXONOMY_UNAVAILABLE";
  public static final String MATCHING_UNAVAILABLE = "JOB_DISCOVERY_MATCHING_UNAVAILABLE";
  public static final String EXPANSION_UNAVAILABLE = "JOB_DISCOVERY_EXPANSION_UNAVAILABLE";
  public static final String INDEX_UNAVAILABLE = "JOB_DISCOVERY_INDEX_UNAVAILABLE";

  private JobDiscoveryErrors() {}

  public static Error invalidCriteria(String message) {
    return Error.validation(INVALID_CRITERIA, message);
  }

  public static Error emptyCriteria() {
    return Error.validation(EMPTY_CRITERIA, "A saved search needs at least one search criterion.");
  }

  public static Error unknownTaxonomyCode(String what) {
    return Error.validation(UNKNOWN_TAXONOMY_CODE, "Unknown " + what + " code.");
  }

  public static Error invalidName() {
    return Error.validation(
        INVALID_NAME, "The name of a saved search must not be blank and at most 100 characters.");
  }

  public static Error notOwner() {
    return Error.forbidden(NOT_OWNER, "The saved search belongs to another job seeker.");
  }

  public static Error jobNotFound() {
    return Error.notFound(JOB_NOT_FOUND, "The job does not exist or is not open.");
  }

  public static Error savedSearchNotFound() {
    return Error.notFound(SAVED_SEARCH_NOT_FOUND, "The saved search does not exist.");
  }

  public static Error notFound() {
    return Error.notFound(NOT_FOUND, "The job seeker does not exist.");
  }

  public static Error jobNotAvailable() {
    return Error.conflict(JOB_NOT_AVAILABLE, "The job is no longer open and cannot be saved.");
  }

  public static Error nameTaken() {
    return Error.conflict(NAME_TAKEN, "A saved search with this name already exists.");
  }

  public static Error concurrentModification() {
    return Error.conflict(CONCURRENT_MODIFICATION, "The saved search was changed by someone else.");
  }

  public static Error searchUnavailable() {
    return Error.unavailable(SEARCH_UNAVAILABLE, "Job search is temporarily unavailable.");
  }

  public static Error taxonomyUnavailable() {
    return Error.unavailable(TAXONOMY_UNAVAILABLE, "The taxonomy is temporarily unavailable.");
  }

  public static Error matchingUnavailable() {
    return Error.unavailable(MATCHING_UNAVAILABLE, "Matching did not answer in time.");
  }

  public static Error expansionUnavailable() {
    return Error.unavailable(EXPANSION_UNAVAILABLE, "Query understanding did not answer in time.");
  }

  public static Error indexUnavailable() {
    return Error.unavailable(INDEX_UNAVAILABLE, "The search index is temporarily unavailable.");
  }
}
