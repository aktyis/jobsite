package org.jobsite.partnerintegration.application.query;

import org.jobsite.partnerintegration.domain.model.StandardField;

/** One standard field with its Schema.org property, description in the asked language, rule. */
public record StandardFieldView(
    StandardField field,
    String schemaOrgProperty,
    String description,
    boolean required,
    String validationRule) {}
