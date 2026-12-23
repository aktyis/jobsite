package org.jobsite.taxonomy.api.dto;

/** POST /taxonomy-change-sets/current/training-programs. */
public record AddTrainingProgramRequest(
    String code, String labelAr, String labelEn, String provider) {}
