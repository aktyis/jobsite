package org.jobsite.taxonomy.api.dto;

/** An occupation. */
public record OccupationResponse(
    String code, String labelAr, String labelEn, String parent, String status, String replacedBy) {}
