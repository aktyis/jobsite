package org.jobsite.jobposting.contracts.api;

/**
 * A language requirement of a posting (package §9.3).
 *
 * @param language language code
 * @param levelCode {@code LANGUAGE_LEVEL} reference code
 */
public record LanguageRequirementView(String language, String levelCode) {}
