package org.jobsite.taxonomy.contracts.api;

import org.jobsite.buildingblocks.sharedkernel.OccupationCode;

/**
 * An occupation (ISCO hierarchy).
 *
 * @param code occupation code
 * @param labelAr Arabic label
 * @param labelEn English label
 * @param parent parent code; {@code null} for a root
 * @param status ACTIVE or RETIRED
 * @param replacedBy replacement code; {@code null} unless RETIRED with a replacement
 */
public record OccupationView(
    OccupationCode code,
    String labelAr,
    String labelEn,
    OccupationCode parent,
    TaxonomyItemStatus status,
    OccupationCode replacedBy) {}
