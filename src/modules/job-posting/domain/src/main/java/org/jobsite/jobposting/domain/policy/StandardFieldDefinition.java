package org.jobsite.jobposting.domain.policy;

public record StandardFieldDefinition(
    String property,
    String schemaOrgProperty,
    String descriptionEn,
    String descriptionAr,
    boolean requiredForEmployer,
    boolean requiredForPartner,
    String validationRule) {}
