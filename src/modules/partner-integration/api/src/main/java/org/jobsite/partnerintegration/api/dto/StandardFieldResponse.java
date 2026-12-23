package org.jobsite.partnerintegration.api.dto;

/** One standard field of the job schema. */
public record StandardFieldResponse(
    String field,
    String schemaOrgProperty,
    String description,
    boolean required,
    String validationRule) {}
