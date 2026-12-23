package org.jobsite.taxonomy.api.dto;

/** A training program. */
public record TrainingProgramResponse(
    String code,
    String labelAr,
    String labelEn,
    String provider,
    String status,
    String replacedBy) {}
