package org.jobsite.jobposting.contracts.api;

/**
 * One field of the standard job schema (package §9.3). {@code property} names stay 1:1 with the
 * kernel {@code CanonicalJobPosting} component names (BC-08 C-3).
 *
 * @param property {@code CanonicalJobPosting} component name
 * @param schemaOrgProperty Schema.org property path
 * @param descriptionEn English description
 * @param descriptionAr Arabic description
 * @param requiredForEmployer required for employer postings
 * @param requiredForPartner required for partner postings
 * @param validationRule validation rule, may be {@code null}
 */
public record StandardFieldView(
    String property,
    String schemaOrgProperty,
    String descriptionEn,
    String descriptionAr,
    boolean requiredForEmployer,
    boolean requiredForPartner,
    String validationRule) {}
