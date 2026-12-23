package org.jobsite.taxonomy.contracts.api;

import java.util.Map;

/**
 * An item of a reference list.
 *
 * @param code item code (K-11 format)
 * @param labelAr Arabic label
 * @param labelEn English label
 * @param order position (rank for ordered lists)
 * @param attributes item attributes, e.g. {@code region} for GOVERNORATE
 * @param status ACTIVE or RETIRED
 */
public record ReferenceItemView(
    String code,
    String labelAr,
    String labelEn,
    int order,
    Map<String, String> attributes,
    TaxonomyItemStatus status) {}
