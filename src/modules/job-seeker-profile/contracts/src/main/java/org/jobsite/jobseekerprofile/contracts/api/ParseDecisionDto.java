package org.jobsite.jobseekerprofile.contracts.api;

import java.util.UUID;

/**
 * The seeker's decision on one extracted field (package §9.3, G-XQ-05).
 *
 * @param fieldId the extracted field ({@code ExtractedFieldView.fieldId} of BC-09)
 * @param decision {@code ACCEPTED}, {@code CORRECTED} or {@code REJECTED}
 * @param correctedValue the corrected value; {@code null} unless {@code CORRECTED}
 */
public record ParseDecisionDto(UUID fieldId, String decision, String correctedValue) {}
