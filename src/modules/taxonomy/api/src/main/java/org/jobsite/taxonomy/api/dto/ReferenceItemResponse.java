package org.jobsite.taxonomy.api.dto;

import java.util.Map;

/** An item of a reference list. */
public record ReferenceItemResponse(
    String code,
    String labelAr,
    String labelEn,
    int order,
    Map<String, String> attributes,
    String status) {}
