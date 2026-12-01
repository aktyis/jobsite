package org.jobsite.taxonomy.contracts.api;

import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;

/**
 * A training program.
 *
 * @param code program code
 * @param labelAr Arabic label
 * @param labelEn English label
 * @param provider provider; may be {@code null}
 * @param status ACTIVE or RETIRED
 * @param replacedBy replacement code; {@code null} unless RETIRED with a replacement
 */
public record TrainingProgramView(
    TrainingProgramCode code,
    String labelAr,
    String labelEn,
    String provider,
    TaxonomyItemStatus status,
    TrainingProgramCode replacedBy) {}
