package org.jobsite.jobdiscovery.domain.model;

import java.util.Locale;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Name of a saved search: non-blank, at most 100 characters; unique per owner when normalised. */
public record SavedSearchName(String value) implements ValueObject {

  public static final int MAX_LENGTH = 100;

  public SavedSearchName {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("saved search name must not be blank");
    }
    if (value.strip().length() > MAX_LENGTH) {
      throw new IllegalArgumentException("saved search name is longer than " + MAX_LENGTH);
    }
    value = value.strip();
  }

  /** The name or {@code JOB_DISCOVERY_INVALID_NAME}. */
  public static Result<SavedSearchName> of(String raw) {
    if (raw == null || raw.isBlank() || raw.strip().length() > MAX_LENGTH) {
      return Result.failure(JobDiscoveryErrors.invalidName());
    }
    return Result.success(new SavedSearchName(raw));
  }

  /** Trimmed, lower case ({@code Locale.ROOT}): the uniqueness key. */
  public String normalized() {
    return value.toLowerCase(Locale.ROOT);
  }
}
