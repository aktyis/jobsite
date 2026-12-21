package org.jobsite.jobseekerprofile.domain.model;

import java.util.UUID;

/** A parsed CV field as the {@code ParsedResumeSource} port returns it (BC-09 view, 1:1). */
public record ExtractedField(
    UUID fieldId,
    String section,
    String rawValue,
    String normalizedValue,
    int confidence,
    boolean needsReview) {}
