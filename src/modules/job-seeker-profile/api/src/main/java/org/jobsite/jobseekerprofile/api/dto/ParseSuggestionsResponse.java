package org.jobsite.jobseekerprofile.api.dto;

import java.util.List;
import java.util.UUID;

/** Pending CV suggestions of the current resume. */
public record ParseSuggestionsResponse(UUID resumeId, boolean parseFailed, List<Field> fields) {

  /** One extracted field. */
  public record Field(
      UUID fieldId,
      String section,
      String rawValue,
      String normalizedValue,
      int confidence,
      boolean needsReview) {}
}
