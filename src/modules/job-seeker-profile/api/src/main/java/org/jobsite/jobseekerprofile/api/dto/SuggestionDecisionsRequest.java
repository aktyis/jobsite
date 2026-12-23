package org.jobsite.jobseekerprofile.api.dto;

import java.util.List;
import java.util.UUID;

/** Body of {@code POST /job-seekers/me/parse-suggestions/decisions}. */
public record SuggestionDecisionsRequest(
    List<UUID> accepted, List<Corrected> corrected, List<UUID> rejected) {

  /** A field accepted with a corrected value. */
  public record Corrected(UUID fieldId, String value) {}
}
