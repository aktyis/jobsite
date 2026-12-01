package org.jobsite.jobposting.contracts.api;

/**
 * A required skill of a posting (package §9.3).
 *
 * @param skillCode {@code SkillCode} value
 * @param importance importance name
 */
public record RequiredSkillView(String skillCode, String importance) {}
