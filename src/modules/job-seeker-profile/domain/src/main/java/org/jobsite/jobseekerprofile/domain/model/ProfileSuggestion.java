package org.jobsite.jobseekerprofile.domain.model;

import java.util.Objects;
import java.util.UUID;

/** One pending field parsed from the current CV (INV-BC04-04). */
public record ProfileSuggestion(
    UUID fieldId,
    ResumeId resumeId,
    UUID parsedResumeId,
    String section,
    String rawValue,
    String normalizedValue,
    int confidence,
    boolean needsReview) {

  public ProfileSuggestion {
    Objects.requireNonNull(fieldId, "fieldId");
    Objects.requireNonNull(resumeId, "resumeId");
    Objects.requireNonNull(section, "section");
  }
}
