package org.jobsite.partnerintegration.domain.model;

/** One standard field of the job schema as BC-08 sees it (package §5.1). */
public record StandardFieldSpec(
    StandardField field,
    String schemaOrgProperty,
    String descriptionEn,
    String descriptionAr,
    boolean requiredForPartner,
    String validationRule) {}
