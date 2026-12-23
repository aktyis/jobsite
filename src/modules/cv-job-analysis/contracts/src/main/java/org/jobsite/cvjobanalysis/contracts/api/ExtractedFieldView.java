package org.jobsite.cvjobanalysis.contracts.api;

import java.util.UUID;

/**
 * One field extracted from a CV.
 *
 * @param fieldId field id; BC-04 echoes it in {@code ParseDecisionDto.fieldId}
 * @param section {@code FieldSection} name
 * @param rawValue text as found in the CV
 * @param normalizedValue nullable; the {@code SkillCode} value for SKILL fields
 * @param confidence 0..100
 * @param needsReview true if the confidence was low at parse time
 */
public record ExtractedFieldView(
    UUID fieldId,
    String section,
    String rawValue,
    String normalizedValue,
    int confidence,
    boolean needsReview) {}
